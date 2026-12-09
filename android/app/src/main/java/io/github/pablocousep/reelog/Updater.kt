package io.github.pablocousep.reelog

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.os.Build
import android.provider.Settings
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Actualizador seguro de APK para la variante GitHub. */
class Updater(private val activity: Activity, private val listener: Listener) {
    interface Listener { fun onUpdateState(json: String) }

    companion object {
        const val ACTION_STATUS = "io.github.pablocousep.reelog.UPDATE_STATUS"
        private const val MIN_GAP = 10 * 60 * 1000L
        @JvmStatic fun enabled(): Boolean = BuildConfig.SELF_UPDATE && BuildConfig.UPDATE_BASE.startsWith("https://github.com/")
    }

    @Volatile private var state = "none"
    @Volatile private var remoteCode = 0L
    @Volatile private var progress = 0
    @Volatile private var errorMessage = ""
    @Volatile private var lastCheck = 0L
    @Volatile private var busy = false

    init { cleanOld() }

    @Synchronized fun stateJson(): String = JSONObject().put("enabled", enabled())
        .put("state", state).put("current", BuildConfig.VERSION_CODE).put("remote", remoteCode)
        .put("progress", progress).put("error", errorMessage).toString()

    private fun publish() = listener.onUpdateState(stateJson())

    @Synchronized private fun setState(value: String) { state = value }

    fun check(force: Boolean) {
        if (!enabled()) return
        synchronized(this) {
            if (busy || state == "installing") return
            if (!force && System.currentTimeMillis() - lastCheck < MIN_GAP) return
            if (state == "ready" && !force) return
            busy = true
            lastCheck = System.currentTimeMillis()
        }
        Thread({
            try { runCheck(force) } catch (failure: Throwable) {
                synchronized(this) { state = "error"; errorMessage = failure.message.orEmpty() }
                publish()
            } finally { synchronized(this) { busy = false } }
        }, "reelog-update").start()
    }

    private fun runCheck(force: Boolean) {
        if (force) { setState("checking"); publish() }
        val version = JSONObject(String(get("${BuildConfig.UPDATE_BASE}latest/download/version.json", 64 * 1024), Charsets.UTF_8))
        val code = version.getLong("versionCode")
        synchronized(this) { remoteCode = code; errorMessage = "" }
        if (code <= BuildConfig.VERSION_CODE) { setState("none"); publish(); return }
        val apk = apkFile(code)
        if (apk.exists() && isValid(apk, code)) { setState("ready"); publish(); return }
        synchronized(this) { state = "downloading"; progress = 0 }
        publish()
        val temporary = File(apk.path + ".part")
        download("${BuildConfig.UPDATE_BASE}latest/download/reelog.apk", temporary)
        if (!isValid(temporary, code)) { temporary.delete(); kotlin.error("El archivo descargado no es la versión esperada") }
        if (!temporary.renameTo(apk)) kotlin.error("No se pudo guardar la actualización")
        setState("ready"); publish()
    }

    fun install() {
        if (!enabled()) return
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
            runCatching { activity.startActivity(settings) }
            synchronized(this) { state = "ready"; errorMessage = "Permite instalar aplicaciones desde Reelog y vuelve a pulsar Instalar." }
            publish()
            return
        }
        val code: Long
        synchronized(this) { if (state != "ready") return; code = remoteCode; state = "installing" }
        publish()
        Thread({
            try {
                val apk = apkFile(code)
                val installer = activity.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(activity.packageName)
                    if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                }
                val id = installer.createSession(params)
                val session = installer.openSession(id)
                try {
                    FileInputStream(apk).use { input ->
                        session.openWrite("reelog.apk", 0, apk.length()).use { output ->
                            input.copyTo(output, 64 * 1024)
                            session.fsync(output)
                        }
                    }
                    val intent = Intent(activity, ReelogActivity::class.java).setAction(ACTION_STATUS)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getActivity(activity, 41, intent, flags)
                    session.commit(pending.intentSender)
                } finally { session.close() }
            } catch (failure: Throwable) {
                synchronized(this) { state = "ready"; errorMessage = failure.message.orEmpty() }
                publish()
            }
        }, "reelog-install").start()
    }

    fun onStatus(intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)
            if (confirm != null) {
                runCatching { activity.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onSuccess { return }
            }
        }
        synchronized(this) {
            state = "ready"
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
            errorMessage = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) "" else message.orEmpty()
        }
        publish()
    }

    private fun dir(): File = File(activity.cacheDir, "updates").apply { if (!exists()) mkdirs() }
    private fun apkFile(code: Long) = File(dir(), "reelog-$code.apk")

    private fun cleanOld() {
        dir().listFiles()?.forEach { file ->
            val name = file.name
            if (name.endsWith(".part")) file.delete()
            else {
                val code = name.removePrefix("reelog-").removeSuffix(".apk").toLongOrNull()
                if (code == null || code <= BuildConfig.VERSION_CODE) file.delete()
            }
        }
    }

    private fun isValid(file: File, code: Long): Boolean {
        val info: PackageInfo = activity.packageManager.getPackageArchiveInfo(file.path, 0) ?: return false
        if (info.packageName != activity.packageName) return false
        val version = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        return version == code
    }

    private fun open(url: String): HttpURLConnection {
        if (!url.startsWith(BuildConfig.UPDATE_BASE)) kotlin.error("Origen no permitido")
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000; connection.readTimeout = 30000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "Reelog-Android")
        connection.setRequestProperty("Cache-Control", "no-cache")
        if (connection.responseCode != 200) kotlin.error("HTTP ${connection.responseCode}")
        if (connection.url.protocol != "https") kotlin.error("Conexión no segura")
        return connection
    }

    private fun get(url: String, maxBytes: Int): ByteArray {
        val connection = open(url)
        try {
            connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count <= 0) break
                    output.write(buffer, 0, count)
                    if (output.size() > maxBytes) kotlin.error("Respuesta demasiado grande")
                }
                return output.toByteArray()
            }
        } finally { connection.disconnect() }
    }

    private fun download(url: String, target: File) {
        val connection = open(url)
        val total = connection.contentLengthLong
        try {
            connection.inputStream.use { input -> FileOutputStream(target).use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L; var last = -1
                while (true) {
                    val count = input.read(buffer)
                    if (count <= 0) break
                    output.write(buffer, 0, count); done += count
                    if (done > 200L * 1024 * 1024) kotlin.error("Archivo demasiado grande")
                    if (total > 0) {
                        val percent = (done * 100 / total).toInt()
                        if (percent != last && percent % 5 == 0) { last = percent; progress = percent; publish() }
                    }
                }
            } }
        } finally { connection.disconnect() }
    }
}
