package io.github.pablocousep.reelog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import dev.chrisbanes.haze.HazeState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.Bus
import io.github.pablocousep.reelog.data.Checkin
import io.github.pablocousep.reelog.data.Dates
import io.github.pablocousep.reelog.data.News
import io.github.pablocousep.reelog.data.Store
import kotlinx.coroutines.delay

private val TABS = listOf(Triple("home", "Inicio", Ic.home), Triple("progress", "Series", Ic.tv), Triple("movies", "Películas", Ic.clap), Triple("activity", "Actividad", Ic.people), Triple("library", "Biblioteca", Ic.lib))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(onExit: () -> Unit) {
    Bus.rev.intValue
    remember { Onb.boot(); 0 }   // la bienvenida, si toca, ya está abierta en el primer fotograma
    BackHandler { if (!Ui.back()) onExit() }
    // Un estado de cristal por pestaña: al cambiar, la fuente vieja se suelta y la nueva se registra limpia
    // (compartido, el cristal se quedaba con la posición sin medir de la pestaña entrante y dejaba de desenfocar)
    val haze = remember(Ui.tab) { HazeState() }
    CompositionLocalProvider(LocalGlass provides haze) {
    Box(Modifier.fillMaxSize().background(C.bg)) {
        // Cambio de pestaña con fundido de entrada (sin AnimatedContent: durante su transición el cristal perdía la fuente)
        key(Ui.tab) {
            val fade = remember { Animatable(0f) }
            LaunchedEffect(Unit) { fade.animateTo(1f, tween(220)) }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) {
            when (Ui.tab) {
                "home" -> HomeScreen()
                "progress" -> SeriesScreen()
                "movies" -> MoviesScreen()
                "activity" -> ActivityScreen()
                else -> LibraryScreen()
            }
            }
        }
        // Barra de navegación flotante
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            NowBar()
            // Barra de cristal con burbuja que se desliza a la pestaña activa (.nav y .nav .ind de la web)
            val idx = TABS.indexOfFirst { it.first == Ui.tab }.coerceAtLeast(0)
            BoxWithConstraints(Modifier.padding(horizontal = 14.dp).widthIn(max = 452.dp).fillMaxWidth()
                .shadow(30.dp, NAV, ambientColor = Color.Black, spotColor = Color.Black)
                .glass(NAV, tint = Color(0x6B1E1E22), blur = 20.dp, sat = 1.4f, bright = .82f, hi = .22f)
                .background(Brush.verticalGradient(0f to Color(0x21FFFFFF), .34f to Color(0x08FFFFFF), .62f to Color.Transparent)).padding(6.dp)) {
                val bw = maxWidth / TABS.size
                // .ind: se desliza con la curva --smooth de la web
                val indX by animateDpAsState(bw * idx, tween(420, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)), label = "ind")
                Box(Modifier.offset(x = indX).size(width = bw, height = 56.dp).clip(IND).background(Color(0x24FFFFFF)).border(1.dp, Color(0x29FFFFFF), IND).topLight(.28f, IND))
                Row {
                    TABS.forEach { (id, label, ic) ->
                        val on = Ui.tab == id
                        val tint by animateColorAsState(if (on) Color.White else Color(0x9EEBEBF5), tween(300), label = "navc")
                        val src = remember { MutableInteractionSource() }
                        val down by src.collectIsPressedAsState()
                        val sc by animateFloatAsState(if (down) .84f else 1f, spring(dampingRatio = .55f, stiffness = 500f), label = "navs")
                        Box(Modifier.width(bw).height(56.dp).clickable(src, null) { if (Ui.tab == id && id == "library") Ui.libList = null; Ui.tab = id; Ui.detail.clear() }, contentAlignment = Alignment.Center) {
                            Icon(ic, label, tint = tint, modifier = Modifier.size(28.dp).scale(sc))
                            if (id == "activity" && (News.unread() > 0 || io.github.pablocousep.reelog.data.Social.unread() > 0)) Box(Modifier.align(Alignment.Center).offset(x = 13.dp, y = (-12).dp).size(8.dp).clip(CircleShape).background(C.accent))
                        }
                    }
                }
            }
        }
        // Ficha (encima de todo, salvo hojas)
        AnimatedVisibility(Ui.detail.isNotEmpty(), enter = slideInVertically(tween(420)) { it } + fadeIn(), exit = slideOutVertically(tween(320)) { it } + fadeOut()) {
            val k = Ui.detail.lastOrNull()
            Box(Modifier.fillMaxSize()) {
                if (k != null) AnimatedContent(k, transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) }, label = "det") { DetailScreen(it) }
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)) { NowBar() }
            }
        }
        // Tráiler de YouTube a pantalla completa
        TrailerPlayer()
        // Introducción de la primera vez (por encima de todo salvo avisos y hojas)
        Onboarding()
        // Aviso breve y snack «Marcar hasta aquí»
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp, start = 16.dp, end = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedVisibility(Ui.toast != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                Text(Ui.toast.orEmpty(), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.glass(TOAST, tint = Color(0xBF28282C), border = Color(0x1FFFFFFF), blur = 20.dp, sat = 1f).padding(horizontal = 18.dp, vertical = 11.dp))
            }
            val sn = Ui.snack
            AnimatedVisibility(sn != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                if (sn != null) Row(Modifier.glass(TOAST, tint = Color(0xCC28282C), blur = 22.dp, sat = 1.6f, hi = .18f).padding(start = 16.dp, end = 9.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(sn.text, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(end = 10.dp))
                    Text(sn.action, color = Color.Black, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).clickable { sn.run() }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
    }
    // Hojas
    val s = Ui.sheet
    if (s != null) {
        val st = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { Ui.closeSheet() }, sheetState = st, containerColor = C.sheet, scrimColor = Color(0x99000000),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 5.dp).clip(CircleShape).background(Color(0xFF48484A))) }) {
            NoGlass { AnimatedContent(s, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "sheet") { SheetBody(it) } }
        }
    }
    }
}

private val NAV = RoundedCornerShape(36.dp)
private val IND = RoundedCornerShape(30.dp)
private val TOAST = RoundedCornerShape(22.dp)
private val NOW = RoundedCornerShape(22.dp)

/** «Viendo ahora»: cuenta atrás y hora a la que acaba */
@Composable
private fun NowBar() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val c = Checkin.cur ?: return
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(c) { while (true) { delay(15000); tick++ } }
    tick
    val tot = c.dur * 60000L; val el = Checkin.elapsed(); val left = tot - el; val pct = (el / tot.toFloat()).coerceIn(0f, 1f)
    val mins = maxOf(1, Math.ceil(left / 60000.0).toInt()); val end = Dates.hhmm(System.currentTimeMillis() + maxOf(0, left))
    val what = if (c.s > 0) "T${c.s} · E${c.e}" + if (c.name.isNotEmpty() && !Store.spoil) " · ${c.name}" else "" else "Película"
    val st = if (left <= 0) "¡Terminado! Toca ✓ para marcarlo" else if (c.pause > 0) "En pausa · quedan $mins min" else "Quedan $mins min · acaba a las $end"
    LaunchedEffect(left <= 0) { if (left <= 0 && !c.told) { Checkin.told(); Ui.show("Ha terminado ${c.title}. Toca ✓ para marcarlo como visto") } }
    Row(Modifier.padding(bottom = 8.dp).widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 12.dp).glass(NOW, tint = Color(0x9E1E1E22), blur = 28.dp, hi = .18f, border = if (left <= 0) Color(0x9930D158) else Color(0x24FFFFFF)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp, 54.dp).clip(RoundedCornerShape(8.dp)).background(C.elev2).clickable { Ui.open(c.k) }) { Img(c.poster, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp).clickable { Ui.open(c.k) }) {
            Text(c.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$what · $st", color = C.dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            ProgressBar(pct, Modifier.padding(top = 6.dp))
        }
        NbBtn(if (c.pause > 0) Ic.play else Ic.pause) { Checkin.togglePause() }
        NbBtn(Ic.check, ok = true) { Act.finishCheckin() }
        NbBtn(Ic.x) { Checkin.end() }
    }
}

@Composable
private fun NbBtn(ic: ImageVector, ok: Boolean = false, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.padding(start = 4.dp).size(36.dp).clip(CircleShape).background(if (ok) Color.White else Color(0x1AFFFFFF)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(ic, null, tint = if (ok) Color.Black else Color.White, modifier = Modifier.size(17.dp))
    }
}
