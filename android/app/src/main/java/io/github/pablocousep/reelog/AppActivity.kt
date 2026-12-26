package io.github.pablocousep.reelog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.lifecycleScope
import io.github.pablocousep.reelog.data.*
import io.github.pablocousep.reelog.ui.AppRoot
import io.github.pablocousep.reelog.ui.Native
import io.github.pablocousep.reelog.ui.ReelogTheme
import io.github.pablocousep.reelog.ui.Sheet
import io.github.pablocousep.reelog.ui.Ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** LogEmAll (antes Reelog) nativo: Kotlin + Jetpack Compose (antes era una WebView con index.html). */
class AppActivity : ComponentActivity() {

    private var ready by mutableStateOf(false)
    private var pendingOpen: String? = null
    private var pendingAuth: String? = null
    private var pendingSearch = false
    private lateinit var updater: Updater
    private var nativeJob: Job? = null
    private var updTick: Job? = null
    private var syncTick: kotlinx.coroutines.Job? = null

    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val saveDoc = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try { contentResolver.openOutputStream(uri)?.use { it.write(Store.exportText().toByteArray()) }; Ui.show("Copia guardada") } catch (e: Exception) { Ui.show("No se pudo guardar: ${e.message}") }
    }
    /** Foto de perfil: recorte cuadrado centrado de 256 px en JPEG (como la web) */
    private val pickImg = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        Ui.show("Cargando foto…")
        lifecycleScope.launch {
            val p = withContext(Dispatchers.Default) {
                try {
                    val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
                    var ss = 1; while (minOf(o.outWidth, o.outHeight) / (ss * 2) >= 256) ss *= 2
                    var bm = contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = ss }) } ?: error("vacía")
                    // Respeta la orientación de la foto
                    val rot = try { contentResolver.openInputStream(uri)?.use { when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90; 3 -> 180; 8 -> 270; else -> 0 } } ?: 0 } catch (e: Exception) { 0 }
                    if (rot != 0) bm = android.graphics.Bitmap.createBitmap(bm, 0, 0, bm.width, bm.height, android.graphics.Matrix().apply { postRotate(rot.toFloat()) }, true)
                    val s = minOf(bm.width, bm.height)
                    val sq = android.graphics.Bitmap.createScaledBitmap(android.graphics.Bitmap.createBitmap(bm, (bm.width - s) / 2, (bm.height - s) / 2, s, s), 256, 256, true)
                    val out = java.io.ByteArrayOutputStream(); sq.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, out)
                    "data:image/jpeg;base64," + android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
                } catch (e: Exception) { null }
            }
            if (p == null) { Ui.show("No se pudo leer esa imagen. Prueba con otra (JPG o PNG)."); return@launch }
            Store.photo = p; Store.save(); Ui.show("Foto actualizada")
            io.github.pablocousep.reelog.data.Social.photoSync()
        }
    }
    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val t = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val e = Store.importText(t); Ui.show(e ?: "Datos importados"); if (e == null) Ui.sheet = null
        } catch (e: Exception) { Ui.show("No se pudo leer el archivo") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installCrashLog()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        updater = Updater(this)
        wireNative()
        setContent {
            ReelogTheme {
                if (ready) AppRoot(onExit = { finish() }) else Box(Modifier.fillMaxSize().background(Color.Black))
            }
        }
        handleIntent(intent)
        lifecycleScope.launch { boot() }
        try { Notifier.schedule(this) } catch (e: Throwable) { Notifier.error(this, e) }
    }

    /** Arranque: datos locales (o los del WebView anterior), catálogo, nube y novedades */
    private suspend fun boot() {
        Kv.dir = filesDir
        if (!Store.hasLocalFile()) Migration.fromWebView(this)   // primera vez tras pasar de la WebView a nativo
        withContext(Dispatchers.IO) { Store.init(this@AppActivity); News.init(); Cloud.init(); Checkin.init() }
        Store.onSaved = {
            Cloud.mark()
            nativeJob?.cancel()
            nativeJob = lifecycleScope.launch { delay(1200); withContext(Dispatchers.IO) { Notifier.syncFromStore(applicationContext) } }
        }
        ready = true
        deliver()
        try { Tmdb.loadRemote() } catch (e: Exception) { Tmdb.goOff(e) }
        if (Cloud.logged()) Cloud.sync()
        launchLater(2500) { Platforms.refresh() }
        launchLater(3000) { Tmdb.animeScan() }   // lo guardado antes de la sección Anime, a su sitio
        launchLater(2000) { io.github.pablocousep.reelog.data.Social.load() }   // amigos: solicitudes y recomendaciones
        launchLater(1500) {
            val c = News.check(); if (c > 0) Ui.show("$c novedad${if (c > 1) "es" else ""} de lo que sigues")
            withContext(Dispatchers.IO) { Notifier.syncFromStore(applicationContext) }   // los widgets, con las fechas al día
        }
        withContext(Dispatchers.IO) { Notifier.syncFromStore(applicationContext) }
        // La primera vez pide permiso y activa las notificaciones
        if (!Store.notifAsked && Store.onboarded) { Store.notifAsked = true; Store.save(); delay(2500); setNotif(true) }
        // Un cierre por un fallo se avisa una vez; el detalle queda en Ajustes hasta que se copia
        Notifier.prefs(this).let { p -> p.getString("crash", "").orEmpty().let { c -> if (c.isNotEmpty()) { p.edit().remove("crash").putString("crashLog", c).apply(); Ui.show("La app se cerró por un fallo. Tienes el detalle en Ajustes") } } }
    }
    private fun launchLater(ms: Long, b: suspend () -> Unit) = lifecycleScope.launch { delay(ms); try { b() } catch (e: Exception) { } }

    private fun wireNative() {
        Native.notifState = { Triple(Notifier.enabled(this), Notifier.permitted(this), Notifier.prefs(this).let { it.getString("crash", "")!!.ifEmpty { it.getString("err", "")!! } }) }
        Native.setNotif = ::setNotif
        Native.testNotif = {
            if (needsPermission()) notifPerm.launch(Notifier.PERM) else Thread { Notifier.test(applicationContext) }.start()
        }
        Native.crashLog = { Notifier.prefs(this).getString("crashLog", "").orEmpty() }
        Native.clearCrash = { Notifier.prefs(this).edit().remove("crashLog").apply() }
        Native.openUrl = { u -> try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) { Notifier.error(this, e) } }
        Native.exportFile = { saveDoc.launch("logemall-${Dates.today()}.json") }
        Native.importFile = { openDoc.launch(arrayOf("application/json", "text/plain", "*/*")) }
        Native.copy = { t -> (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("LogEmAll", t)) }
        Native.shareText = { t -> try { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Invitar a LogEmAll")) } catch (e: Exception) { } }
        Native.pickPhoto = { pickImg.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        Native.googleSignIn = { lifecycleScope.launch { GoogleSignIn.run(this@AppActivity) } }
        Native.paste = { (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty() }
        Native.updater = updater
        Native.appIcon = { AppIcon.elegido(this) }
        Native.setAppIcon = { AppIcon.elegir(this, it) }
    }

    private fun needsPermission() = Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Notifier.PERM) != PackageManager.PERMISSION_GRANTED

    private fun setNotif(on: Boolean) {
        try {
            Notifier.prefs(this).edit().putBoolean("enabled", on).remove("err").remove("crash").apply()
            if (on && needsPermission()) notifPerm.launch(Notifier.PERM)   // primero el permiso
            Notifier.channel(this); Notifier.schedule(this)
            if (on) Thread({ try { Notifier.syncFromStore(applicationContext); Notifier.check(applicationContext) } catch (e: Throwable) { Notifier.error(applicationContext, e) } }, "reelog-check-now").start()
        } catch (e: Throwable) { Notifier.error(this, e) }
    }

    /** Si la app se cierra por un fallo, guarda el motivo para enseñarlo en Ajustes al volver a abrirla. */
    private fun installCrashLog() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sb = StringBuilder(e.toString()); e.stackTrace.take(6).forEach { sb.append("\n  at ").append(it) }
                Notifier.prefs(applicationContext).edit().putString("crash", sb.toString()).commit()
            } catch (_: Throwable) { }
            prev?.uncaughtException(t, e)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent); handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        abreOtra = false
        updater.check(false)
        updTick?.cancel()
        updTick = lifecycleScope.launch { while (true) { delay(30 * 60 * 1000L); updater.check(false) } }   // con la app abierta, cada 30 minutos
        if (ready && Cloud.logged() && System.currentTimeMillis() - Cloud.lastSync > 60_000) lifecycleScope.launch { Cloud.sync() }
        // Con la app delante, trae cada 20 s lo que cambies en otro dispositivo (como la web publicada)
        syncTick?.cancel()
        syncTick = lifecycleScope.launch { while (true) { delay(20_000); if (ready && Cloud.logged()) Cloud.sync() } }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) updater.installQuiet()   // auto-actualización sin interrumpir
        // El icono elegido en Ajustes se cambia al salir; no si vas a volver (foto, Google, compartir…) ni al apagar la pantalla
        if (!isChangingConfigurations && !abreOtra && (getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isInteractive) AppIcon.aplicar(this)
    }

    /** true mientras tienes delante otra pantalla que ha abierto la app: selector de fotos, navegador, compartir… */
    private var abreOtra = false
    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) { abreOtra = true; super.startActivityForResult(intent, requestCode, options) }

    override fun onPause() {
        super.onPause()
        updTick?.cancel(); syncTick?.cancel()
        Platforms.flush()
        if (ready && Cloud.logged() && Cloud.dirty) Cloud.scope.launch { Cloud.sync() }
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        i.data?.takeIf { it.scheme == "reelog" }?.let { pendingAuth = it.toString(); i.data = null }   // vuelta de Google (reelog://auth#…)
        if (i.hasExtra("search")) { i.removeExtra("search"); pendingSearch = true }                    // botón «Buscar» del widget
        i.getStringExtra("open")?.let { pendingOpen = it.replace(Regex("[^a-z0-9]"), ""); i.removeExtra("open") }   // notificación o widget
        deliver()
    }

    private fun deliver() {
        if (!ready) return
        pendingAuth?.let { a ->
            pendingAuth = null
            lifecycleScope.launch {
                when (val r = Cloud.finishOAuth(a)) {
                    null -> { Ui.show("¡Hola${Cloud.user?.name?.split(" ")?.firstOrNull()?.let { ", $it" } ?: ""}! Tus datos están sincronizados"); Ui.sheet = null }
                    "recovery" -> Ui.sheet = Sheet.NewPassword
                    else -> Ui.show(r)
                }
            }
        }
        if (pendingSearch) { pendingSearch = false; Ui.sheet = null; Ui.detail.clear(); Ui.tab = "home"; Ui.focusSearch++ }
        pendingOpen?.let { k -> pendingOpen = null; if (Regex("^[mt]\\d+$").matches(k)) lifecycleScope.launch { delay(350); Ui.open(k) } }
    }
}
