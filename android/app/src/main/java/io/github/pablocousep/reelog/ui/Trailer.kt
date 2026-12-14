package io.github.pablocousep.reelog.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/* Tráiler de YouTube, como en la app de YouTube:
   - Se reproduce en el banner de su ficha y se desplaza con ella.
   - Al deslizar la ficha hacia abajo (o al salir de ella) pasa a una esquina y sigue sonando mientras navegas;
     al volver arriba en su ficha regresa al banner.
   - Tocar el pequeño lleva a su ficha; se puede arrastrar de esquina a esquina o tirarlo hacia abajo para cerrarlo.
   - En el banner sube hasta arriba, bajo la hora y la batería (recortando un poco los lados).
   - Al tumbar el móvil se pone a pantalla completa; al ponerlo vertical vuelve. Respeta el bloqueo de giro.
   Es siempre el mismo reproductor: al cambiar de sitio no se corta. */
private tailrec fun android.content.Context.activity(): android.app.Activity? =
    this as? android.app.Activity ?: (this as? android.content.ContextWrapper)?.baseContext?.activity()

/** Gira la pantalla y oculta las barras del sistema mientras el tráiler está a pantalla completa */
@Composable
private fun TrailerRotation() {
    val act = LocalContext.current.activity() ?: return
    DisposableEffect(act) {
        val l = object : android.view.OrientationEventListener(act) {
            override fun onOrientationChanged(o: Int) {
                if (o == ORIENTATION_UNKNOWN) return
                val auto = android.provider.Settings.System.getInt(act.contentResolver, android.provider.Settings.System.ACCELEROMETER_ROTATION, 1) == 1
                when {
                    o in 245..295 -> if (auto && !Ui.trailerHold) Ui.trailerFull = 1
                    o in 65..115 -> if (auto && !Ui.trailerHold) Ui.trailerFull = 2
                    o <= 25 || o >= 335 -> { Ui.trailerHold = false; Ui.trailerFull = 0 }
                }
            }
        }
        l.enable()
        onDispose { l.disable(); Ui.trailerFull = 0; Ui.trailerHold = false }
    }
    val full = Ui.trailerFull
    LaunchedEffect(full) {
        val c = androidx.core.view.WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (full != 0) {
            act.requestedOrientation = if (full == 1) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            c.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            c.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        } else {
            act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            c.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(act) { onDispose {
        act.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        androidx.core.view.WindowCompat.getInsetsController(act.window, act.window.decorView).show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    } }
}
@Composable
fun TrailerPlayer() {
    val id = Ui.trailer ?: return
    val d = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(d).toFloat()
    val bottom = WindowInsets.navigationBars.getBottom(d).toFloat()
    val dock = Ui.trailerDock
    var lastDock by remember { mutableStateOf<Rect?>(null) }
    if (dock != null) lastDock = dock
    // En el banner mientras se vea al menos la mitad del vídeo
    val docked = dock != null && dock.bottom > top + dock.height * .5f && Ui.detail.lastOrNull() == Ui.trailerKey
    val ease = CubicBezierEasing(.22f, 1f, .36f, 1f)
    // Al pulsar «Ver tráiler» en su ficha empieza ya en el banner: espera (invisible) a saber dónde está, sin volar desde la esquina
    val inDetail = Ui.detail.lastOrNull() == Ui.trailerKey
    var placed by remember(id) { mutableStateOf(!inDetail) }
    LaunchedEffect(id, dock != null) { if (dock != null) placed = true }
    val anim = remember(id) { Animatable(if (inDetail) 0f else 1f) }   // 0 = en el banner, 1 = en la esquina
    LaunchedEffect(docked, placed) { if (placed) anim.animateTo(if (docked) 0f else 1f, tween(380, easing = ease)) }
    var left by remember { mutableStateOf(false) }
    val dragX = remember { Animatable(0f) }; val dragY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    TrailerRotation()
    val full = Ui.trailerFull != 0

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val m = with(d) { 12.dp.toPx() }
        val mw = minOf(W * .5f, with(d) { 240.dp.toPx() }); val mh = mw * 9f / 16f
        val my = H - bottom - with(d) { 96.dp.toPx() } - mh            // encima de la barra de pestañas
        val mx = if (left) m else W - mw - m
        val from = dock ?: lastDock ?: Rect(mx, my, mx + mw, my + mh)
        val e = if (full) 0f else anim.value
        var w = lerp(from.width, mw, e); var h = lerp(from.height, mh, e)
        var x = lerp(from.left, mx, e) + dragX.value
        var y = lerp(from.top, my, e) + dragY.value
        if (full) { w = W; h = H; x = 0f; y = 0f }
        val r = with(d) { (12f * e).dp }
        Box(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.graphicsLayer { alpha = if (placed || full) 1f else 0f }.size(with(d) { w.toDp() }, with(d) { h.toDp() })
            .shadow(with(d) { (18f * e).dp }, RoundedCornerShape(r), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(r)).background(Color.Black), contentAlignment = Alignment.Center) {
            // El vídeo es 16:9: en el banner (más alto) se recorta por los lados; a pantalla completa cabe entero
            val pw = if (full) minOf(w, h * 16f / 9f) else maxOf(w, h * 16f / 9f)
            val ph = pw * 9f / 16f
            val owner = LocalLifecycleOwner.current
            key(id) {
                AndroidView(factory = { ctx ->
                    YouTubePlayerView(ctx).apply {
                        enableAutomaticInitialization = false
                        owner.lifecycle.addObserver(this)
                        val opts = IFramePlayerOptions.Builder(ctx).controls(1).fullscreen(0).rel(0).ivLoadPolicy(3).ccLoadPolicy(0).build()
                        initialize(object : AbstractYouTubePlayerListener() {
                            override fun onReady(youTubePlayer: YouTubePlayer) { youTubePlayer.loadVideo(id, 0f) }
                        }, true, opts)
                    }
                }, onRelease = { it.release() }, modifier = Modifier.requiredSize(with(d) { pw.toDp() }, with(d) { ph.toDp() }))
            }
            if (docked && e < .05f && !full) {
                Box(Modifier.align(Alignment.TopStart).padding(top = with(d) { top.toDp() } + 10.dp, start = 10.dp).size(36.dp).clip(CircleShape).background(Color(0x80000000)).clickable { Ui.closeDetail() },
                    contentAlignment = Alignment.Center) { Icon(Ic.down, "Cerrar ficha", tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            if (!docked && !full) {
                // En la esquina el vídeo no recibe toques: tocar lleva a su ficha; arrastrar lo cambia de esquina
                Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures { Ui.trailerKey?.let { k -> if (Ui.detail.lastOrNull() != k) Ui.open(k) }; Ui.trailerTop++ }
                }.pointerInput(mw, mh) {
                    detectDragGestures(onDragEnd = {
                        val gone = dragY.value > mh * .9f
                        val cx = mx + dragX.value + mw / 2
                        scope.launch {
                            if (gone) { Ui.stopTrailer(); dragX.snapTo(0f); dragY.snapTo(0f); return@launch }
                            val toLeft = cx < W / 2
                            val newX = if (toLeft) m else W - mw - m
                            val cur = mx + dragX.value
                            left = toLeft; dragX.snapTo(cur - newX)
                            launch { dragX.animateTo(0f, spring(dampingRatio = .8f, stiffness = 400f)) }
                            launch { dragY.animateTo(0f, spring(dampingRatio = .8f, stiffness = 400f)) }
                        }
                    }) { ch, o -> ch.consume(); scope.launch { dragX.snapTo(dragX.value + o.x); dragY.snapTo((dragY.value + o.y).coerceAtMost(mh * 1.5f)) } }
                })
                Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(26.dp).clip(CircleShape).background(Color(0x99000000)).clickable { Ui.stopTrailer() },
                    contentAlignment = Alignment.Center) { Icon(Ic.x, "Cerrar", tint = Color.White, modifier = Modifier.size(13.dp)) }
            }
        }
    }
}
