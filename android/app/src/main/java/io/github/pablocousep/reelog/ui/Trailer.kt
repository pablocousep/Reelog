package io.github.pablocousep.reelog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.viewinterop.AndroidView
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/* Tráiler de YouTube como en la app de YouTube:
   - En grande: vídeo arriba sobre negro, con el título debajo.
   - Deslizar hacia abajo, la flecha o «atrás» lo minimizan: queda flotando en una esquina y sigue sonando mientras navegas.
   - Tocar el pequeño lo vuelve a abrir en grande; se puede arrastrar de esquina a esquina, o tirarlo hacia abajo para cerrarlo.
   Es siempre el mismo reproductor: al cambiar de tamaño no se corta. */
@Composable
fun TrailerPlayer() {
    val id = Ui.trailer ?: return
    val mini = Ui.trailerMini
    BackHandler(enabled = !mini) { Ui.trailerMini = true }
    val ease = CubicBezierEasing(.22f, 1f, .36f, 1f)
    val anim = remember { Animatable(1f) }                 // 0 = en grande, 1 = pequeño
    LaunchedEffect(id) { anim.snapTo(1f); anim.animateTo(0f, tween(420, easing = ease)) }   // entra creciendo desde la esquina
    LaunchedEffect(mini) { anim.animateTo(if (mini) 1f else 0f, tween(380, easing = ease)) }
    var pull by remember { mutableFloatStateOf(0f) }       // arrastre hacia abajo en grande (px)
    var left by remember { mutableStateOf(false) }          // esquina del pequeño
    val drag = remember { Animatable(0f, Float.VectorConverter) }
    val dragX = remember { Animatable(0f) }; val dragY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val d = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(d).toFloat()
    val bottom = WindowInsets.navigationBars.getBottom(d).toFloat()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val m = with(d) { 12.dp.toPx() }
        val mw = minOf(W * .5f, with(d) { 240.dp.toPx() }); val mh = mw * 9f / 16f
        val my = H - bottom - with(d) { 96.dp.toPx() } - mh            // encima de la barra de pestañas
        val mx = if (left) m else W - mw - m
        val e = (anim.value + (pull / (H * .55f)).coerceIn(0f, 1f) * (1f - anim.value)).coerceIn(0f, 1f)
        val fw = W; val fh = W * 9f / 16f; val fy = top + with(d) { 56.dp.toPx() }
        val w = lerp(fw, mw, e); val h = lerp(fh, mh, e)
        val x = lerp(0f, mx, e) + if (mini) dragX.value else 0f
        val y = lerp(fy, my, e) + if (mini) dragY.value else 0f

        // Fondo negro, barra de arriba y título (solo en grande)
        if (e < .999f) Box(Modifier.fillMaxSize().alpha(1f - e).background(Color.Black)
            .then(if (!mini) Modifier.clickable(remember { MutableInteractionSource() }, null) {}
                .pointerInput(Unit) {
                    detectVerticalDragGestures(onDragEnd = {
                        val go = pull > H * .18f; scope.launch { if (go) { anim.snapTo(e); pull = 0f; Ui.trailerMini = true } else { pull = 0f } }
                    }, onDragCancel = { pull = 0f }) { ch, dy -> ch.consume(); pull = (pull + dy).coerceAtLeast(0f) }
                } else Modifier)) {
            Row(Modifier.statusBarsPadding().padding(horizontal = 8.dp).height(56.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { Ui.trailerMini = true }, contentAlignment = Alignment.Center) {
                    Icon(Ic.chev, "Minimizar", tint = Color.White, modifier = Modifier.size(22.dp).rotate(90f))
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(44.dp).clip(CircleShape).clickable { Ui.trailer = null }, contentAlignment = Alignment.Center) {
                    Icon(Ic.x, "Cerrar", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
            Column(Modifier.offset { IntOffset(0, (fy + fh).roundToInt()) }.padding(horizontal = 18.dp, vertical = 16.dp)) {
                Text(Ui.trailerTitle, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("Tráiler · Desliza hacia abajo para seguir navegando", color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }

        // El reproductor (el mismo en grande y en pequeño)
        val r = with(d) { (12f * e).dp }
        Box(Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.size(with(d) { w.toDp() }, with(d) { h.toDp() })
            .shadow(with(d) { (18f * e).dp }, RoundedCornerShape(r), ambientColor = Color.Black, spotColor = Color.Black)
            .clip(RoundedCornerShape(r)).background(Color.Black)) {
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
                }, onRelease = { it.release() }, modifier = Modifier.fillMaxSize())
            }
            if (mini) {
                // En pequeño, el vídeo no recibe toques: tocar lo abre en grande, arrastrar lo mueve de esquina
                Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { Ui.trailerMini = false } }
                    .pointerInput(Unit) {
                        detectDragGestures(onDragEnd = {
                            val gone = dragY.value > mh * .9f
                            val cx = mx + dragX.value + mw / 2
                            scope.launch {
                                if (gone) { Ui.trailer = null; dragX.snapTo(0f); dragY.snapTo(0f) }
                                else {
                                    val toLeft = cx < W / 2
                                    val newX = if (toLeft) m else W - mw - m
                                    val cur = mx + dragX.value
                                    left = toLeft; dragX.snapTo(cur - newX)
                                    kotlinx.coroutines.coroutineScope {
                                        launch { dragX.animateTo(0f, spring(dampingRatio = .8f, stiffness = 400f)) }
                                        launch { dragY.animateTo(0f, spring(dampingRatio = .8f, stiffness = 400f)) }
                                    }
                                }
                            }
                        }) { ch, o -> ch.consume(); scope.launch { dragX.snapTo(dragX.value + o.x); dragY.snapTo((dragY.value + o.y).coerceAtMost(mh * 1.5f)) } }
                    })
                Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(26.dp).clip(CircleShape).background(Color(0x99000000)).clickable { Ui.trailer = null },
                    contentAlignment = Alignment.Center) { Icon(Ic.x, "Cerrar", tint = Color.White, modifier = Modifier.size(13.dp)) }
            }
        }
    }
}

