package io.github.pablocousep.reelog

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.pablocousep.reelog.data.Net
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Actualizador del APK de GitHub. Solo existe en la variante «github»: la de Google Play lleva un Updater vacío
 * (src/play), sin nada de instalar paquetes.
 * Mira version.json en las releases públicas de pablocousep/LogEmAll; si hay un versionCode mayor,
 * descarga el APK en segundo plano, comprueba que es LogEmAll y de esa versión, y avisa a la interfaz.
 * Con la descarga lista aparece un aviso con «Instalar». Android solo acepta un APK firmado con la misma clave.
 * Auto-actualización: si LogEmAll instaló la versión actual (a partir de la primera actualización desde la app),
 * Android 12+ deja actualizar sin preguntar; entonces se instala sola al salir de la app, sin interrumpir.
 */
class Updater(private val act: Activity) {
    companion object {
        private const val MIN_GAP = 10 * 60 * 1000L   // como mucho una comprobación cada 10 minutos
        @Volatile internal var live: Updater? = null  // el de la pantalla abierta: recibe la respuesta del instalador
        fun enabled() = BuildConfig.SELF_UPDATE && BuildConfig.UPDATE_BASE.startsWith("https://github.com/")
    }

    var ui by mutableStateOf(UpdState()); private set
    var asked = false                 // «Buscar actualizaciones» pulsado: avisar del resultado
    @Volatile private var quiet = false   // instalación en segundo plano: si Android pide confirmación, no interrumpir
    private var lastCheck = 0L
    private var busy = false

    init { live = this; cleanOld() }

    @Synchronized private fun set(s: UpdState) { android.util.Log.i("LogEmAllUpd", "${s.state} ${s.remote} ${s.progress}% ${s.error}"); act.runOnUiThread { ui = s } ; cur = s }
    @Volatile private var cur = UpdState()

    /** Comprueba si hay versión nueva (force: aunque se haya mirado hace poco). */
    fun check(force: Boolean) {
        if (!enabled()) return
        synchronized(this) {
            if (busy || cur.state == "installing") return
            if (!force && System.currentTimeMillis() - lastCheck < MIN_GAP) return
            if (cur.state == "ready" && !force) return
            busy = true; lastCheck = System.currentTimeMillis()
        }
        Thread({
            try { run0(force) } catch (e: Throwable) { set(cur.copy(state = "error", error = e.message.toString())) }
            finally { synchronized(this) { busy = false } }
        }, "reelog-update").start()
    }

    private fun run0(force: Boolean) {
        if (force) set(cur.copy(state = "checking"))
        val v = JSONObject(String(get(BuildConfig.UPDATE_BASE + "latest/download/version.json", 64 * 1024), Charsets.UTF_8))
        val code = v.getLong("versionCode")
        set(cur.copy(remote = code, error = ""))
        if (code <= BuildConfig.VERSION_CODE) { set(cur.copy(state = "none")); return }
        val apk = apkFile(code)
        if (apk.exists() && isValid(apk, code)) { set(cur.copy(state = "ready")); return }
        set(cur.copy(state = "downloading", progress = 0))
        val tmp = File(apk.path + ".part")
        download(BuildConfig.UPDATE_BASE + "latest/download/LogEmAll.apk", tmp)
        if (!isValid(tmp, code)) { tmp.delete(); throw Exception("El archivo descargado no es la versión esperada") }
        if (!tmp.renameTo(apk)) throw Exception("No se pudo guardar la actualización")
        set(cur.copy(state = "ready"))
    }

    /** Android deja actualizar sin preguntar si la versión actual la instaló la propia app (Android 12+). */
    private fun canQuiet(): Boolean = Build.VERSION.SDK_INT >= 31 && try {
        act.packageManager.getInstallSourceInfo(act.packageName).installingPackageName == act.packageName
    } catch (_: Exception) { false }

    /** Al salir de la app: si hay versión descargada y Android no va a preguntar, se instala ya. */
    fun installQuiet() {
        if (cur.state == "ready" && cur.error.isEmpty() && canQuiet()) { quiet = true; install() }
    }

    /** Instala la versión descargada (Android pide confirmación salvo que la app pueda actualizarse sola). */
    fun install() {
        if (!enabled()) return
        val code: Long
        synchronized(this) { if (cur.state != "ready") return; code = cur.remote }
        set(cur.copy(state = "installing"))
        Thread({
            try {
                val apk = apkFile(code)
                val pi = act.packageManager.packageInstaller
                val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                p.setAppPackageName(act.packageName)
                if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                val id = pi.createSession(p)
                val s = pi.openSession(id)
                FileInputStream(apk).use { inp -> s.openWrite("LogEmAll.apk", 0, apk.length()).use { out -> inp.copyTo(out, 64 * 1024); s.fsync(out) } }
                val i = Intent(act, UpdateStatus::class.java)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                s.commit(PendingIntent.getBroadcast(act, 41, i, flags).intentSender)
                s.close()
            } catch (e: Throwable) { set(cur.copy(state = "ready", error = e.message.toString())) }
        }, "reelog-install").start()
    }

    /** Respuesta del instalador de Android (llega por UpdateStatus, que no es accesible para otras apps). */
    @Suppress("DEPRECATION")
    internal fun onStatus(i: Intent) {
        val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION && quiet) { quiet = false; set(cur.copy(state = "ready")); return }   // ya lo instalará con «Instalar»
        quiet = false
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (confirm != null) try { act.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) { }
        }
        // Cancelado o fallido: se puede volver a intentar
        val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        set(cur.copy(state = "ready", error = if (st == PackageInstaller.STATUS_FAILURE_ABORTED) "" else msg.orEmpty()))
    }

    private fun dir(): File = File(act.cacheDir, "updates").also { if (!it.exists()) it.mkdirs() }
    private fun apkFile(code: Long) = File(dir(), "reelog-$code.apk")

    /** Borra descargas de versiones que ya están instaladas. */
    private fun cleanOld() {
        dir().listFiles()?.forEach { f ->
            val n = f.name
            if (n.endsWith(".part")) { f.delete(); return@forEach }
            val c = n.removePrefix("reelog-").removeSuffix(".apk").toLongOrNull()
            if (c == null || c <= BuildConfig.VERSION_CODE) f.delete()
        }
    }

    /** El APK tiene que ser LogEmAll y de la versión anunciada (la firma la comprueba Android al instalar). */
    @Suppress("DEPRECATION")
    private fun isValid(f: File, code: Long): Boolean {
        val info = act.packageManager.getPackageArchiveInfo(f.path, 0) ?: return false
        if (act.packageName != info.packageName) return false
        val c = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return c == code
    }

    private fun open(url: String): okhttp3.Response {
        if (!url.startsWith(BuildConfig.UPDATE_BASE)) throw Exception("Origen no permitido")
        val r = Net.http.newCall(Request.Builder().url(url).header("User-Agent", "Reelog-Android").header("Cache-Control", "no-cache").build()).execute()
        if (r.code != 200) { r.close(); throw Exception("HTTP ${r.code}") }
        if (!r.request.url.isHttps) { r.close(); throw Exception("Conexión no segura") }   // GitHub redirige a su CDN (también https)
        return r
    }

    private fun get(url: String, max: Int): ByteArray = open(url).use { r ->
        val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
        r.body!!.byteStream().use { inp -> while (true) { val n = inp.read(buf); if (n <= 0) break; out.write(buf, 0, n); if (out.size() > max) throw Exception("Respuesta demasiado grande") } }
        out.toByteArray()
    }

    private fun download(url: String, to: File) = open(url).use { r ->
        val total = r.body!!.contentLength()
        r.body!!.byteStream().use { inp ->
            FileOutputStream(to).use { out ->
                val buf = ByteArray(64 * 1024); var done = 0L; var last = -1
                while (true) {
                    val n = inp.read(buf); if (n <= 0) break
                    out.write(buf, 0, n); done += n
                    if (done > 200L * 1024 * 1024) throw Exception("Archivo demasiado grande")
                    if (total > 0) { val p = (done * 100 / total).toInt(); if (p != last && p % 5 == 0) { last = p; set(cur.copy(progress = p)) } }
                }
            }
        }
    }
}

/**
 * Recibe la respuesta del instalador de Android. No está exportado: ninguna otra app puede mandarle un intent
 * para que LogEmAll lo abra en su nombre (antes llegaba a la pantalla principal, que sí es pública).
 */
class UpdateStatus : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Updater.live?.onStatus(i) }
}
