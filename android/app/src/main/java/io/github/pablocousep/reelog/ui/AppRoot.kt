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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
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
import androidx.compose.material3.ModalBottomSheetProperties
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

private val TABS_CINE = listOf(Triple("home", "Inicio", Ic.home), Triple("progress", "Series", Ic.tv), Triple("movies", "Películas", Ic.clap), Triple("activity", "Actividad", Ic.people), Triple("library", "Biblioteca", Ic.lib))
private val TABS_GAMES = listOf(Triple("home", "Inicio", Ic.home), Triple("games", "Juegos", Ic.pad), Triple("activity", "Actividad", Ic.people), Triple("library", "Biblioteca", Ic.lib))
private val TABS_BOOKS = listOf(Triple("home", "Inicio", Ic.home), Triple("books", "Libros", Ic.book), Triple("activity", "Actividad", Ic.people), Triple("library", "Biblioteca", Ic.lib))
private fun tabsOf(s: String) = when (s) { io.github.pablocousep.reelog.data.Sec.GAMES -> TABS_GAMES; io.github.pablocousep.reelog.data.Sec.BOOKS -> TABS_BOOKS; else -> TABS_CINE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(onExit: () -> Unit) {
    Bus.rev.intValue
    remember { Onb.boot(); 0 }   // la bienvenida, si toca, ya está abierta en el primer fotograma
    // Nombre de usuario: al entrar se pide en ese momento (y una vez a las cuentas que ya existían sin él)
    LaunchedEffect(Unit) {
        if (io.github.pablocousep.reelog.data.Cloud.logged() && io.github.pablocousep.reelog.data.Kv.read("reelog_soask") == null) {
            io.github.pablocousep.reelog.data.Kv.write("reelog_soask", "1"); try { io.github.pablocousep.reelog.data.Social.checkName() } catch (e: Exception) { }
        }
    }
    val askName = io.github.pablocousep.reelog.data.Social.askName
    LaunchedEffect(askName, Onb.step, Ui.sheet) {
        if (askName && Onb.step == null && Ui.sheet == null) { io.github.pablocousep.reelog.data.Social.askName = false; if (io.github.pablocousep.reelog.data.Social.me == null) Ui.sheet = Sheet.SoSetup(false) }
    }
    BackHandler { if (!Ui.back()) onExit() }
    // Un estado de cristal por pestaña: al cambiar, la fuente vieja se suelta y la nueva se registra limpia
    // (compartido, el cristal se quedaba con la posición sin medir de la pestaña entrante y dejaba de desenfocar)
    val haze = remember(Ui.tab, Ui.sec) { HazeState() }
    val view = androidx.compose.ui.platform.LocalView.current
    SideEffect { Haptic.view = view }
    // La pestaña a la vista se graba en una capa para poder sacarle una foto: al pulsar otra pestaña de la barra se guarda
    // su último fotograma, que sale deslizándose mientras entra la nueva (como la .view.leaving de la web)
    val shot = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val snap = remember { arrayOfNulls<Any>(2) }   // [0] cuándo, [1] la foto
    // Hacia dónde se desliza: del lado de la pestaña elegida según su orden en la barra (como show() en la web).
    // Al cambiar de sección (Cine y series / Videojuegos) no se desliza: solo aparece
    val lastTab = remember { arrayOf(Ui.tab, "${Ui.sec}") }
    val sw = remember(Ui.tab, Ui.sec) {
        val tabs = tabsOf(Ui.sec)
        val a = tabs.indexOfFirst { it.first == lastTab[0] }; val b = tabs.indexOfFirst { it.first == Ui.tab }
        val d = if (lastTab[1] == "${Ui.sec}" && a >= 0 && b >= 0) Integer.signum(b - a) else 0
        lastTab[0] = Ui.tab; lastTab[1] = "${Ui.sec}"
        val fresh = (snap[0] as? Long)?.let { android.os.SystemClock.uptimeMillis() - it < 1500 } == true
        val out = if (d != 0 && fresh) snap[1] as? androidx.compose.ui.graphics.ImageBitmap else null
        snap[0] = null; snap[1] = null
        d to out
    }
    val dir = sw.first
    val prog = remember(sw) { Animatable(0f) }
    var outgoing by remember(sw) { mutableStateOf(sw.second) }
    LaunchedEffect(sw) { prog.animateTo(1f, if (dir != 0) tween(420, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)) else tween(220)); outgoing = null }
    CompositionLocalProvider(LocalGlass provides haze) {
    Box(Modifier.fillMaxSize().background(C.bg)) {
        // Cambio de pestaña como en la web: la anterior sale hacia un lado (35 %) desvaneciéndose y la nueva entra desde el otro,
        // en 0,42 s y con la curva --smooth; al cambiar de sección, solo fundido. Sin AnimatedContent: durante su transición el
        // cristal perdía la fuente, así que la que sale es su foto
        outgoing?.let { b ->
            androidx.compose.foundation.Image(b, null, Modifier.fillMaxSize().graphicsLayer { alpha = 1f - prog.value; translationX = -dir * size.width * .35f * prog.value },
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
        }
        key(Ui.tab, Ui.sec) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = prog.value; translationX = dir * size.width * .35f * (1f - prog.value) }
                .drawWithContent { shot.record { this@drawWithContent.drawContent() }; drawLayer(shot) }) {
            when (Ui.tab) {
                "home" -> when (Ui.sec) { io.github.pablocousep.reelog.data.Sec.GAMES -> GamesHome(); io.github.pablocousep.reelog.data.Sec.BOOKS -> BooksHome(); else -> HomeScreen() }
                "games" -> GamesScreen()
                "books" -> BooksScreen()
                "progress" -> SeriesScreen()
                "movies" -> MoviesScreen()
                "activity" -> ActivityScreen()
                else -> LibraryScreen()
            }
            }
        }
        // Perfiles: páginas encima de la sección (que sigue debajo tal como estaba); la barra de abajo sigue a la vista
        ProfilePages()
        // Barra de navegación flotante
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            NowBar()
            // Barra de cristal con burbuja que se desliza a la pestaña activa (.nav y .nav .ind de la web)
            val TABS = tabsOf(Ui.sec)
            val idx = TABS.indexOfFirst { it.first == Ui.tab }.coerceAtLeast(0)
            Row(Modifier.padding(horizontal = 14.dp).widthIn(max = 530.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BoxWithConstraints(Modifier.weight(1f)
                .shadow(30.dp, NAV, ambientColor = Color.Black, spotColor = Color.Black)
                .glass(NAV, tint = Color(0x6B1E1E22), blur = 20.dp, sat = 1.4f, bright = .82f, hi = .22f)
                .background(Brush.verticalGradient(0f to Color(0x21FFFFFF), .34f to Color(0x08FFFFFF), .62f to Color.Transparent)).padding(6.dp)) {
                val bw = maxWidth / TABS.size
                // .ind: se desliza con la curva --smooth de la web
                val indX by animateDpAsState(bw * idx, tween(420, easing = CubicBezierEasing(.22f, 1f, .36f, 1f)), label = "ind")
                Box(Modifier.offset(x = indX).size(width = bw, height = 56.dp).clip(IND).background(Color(0x24FFFFFF)))
                Row {
                    TABS.forEach { (id, label, ic) ->
                        val on = Ui.tab == id
                        val tint by animateColorAsState(if (on) Color.White else Color(0x9EEBEBF5), tween(300), label = "navc")
                        val src = remember { MutableInteractionSource() }
                        val down by src.collectIsPressedAsState()
                        // Al pulsar otra pestaña, foto de la que está a la vista para que salga deslizándose
                        LaunchedEffect(down) { if (down && Ui.tab != id) try { val b = shot.toImageBitmap(); snap[0] = android.os.SystemClock.uptimeMillis(); snap[1] = b } catch (e: Exception) { } }
                        val sc by animateFloatAsState(if (down) .84f else 1f, spring(dampingRatio = .55f, stiffness = 500f), label = "navs")
                        Box(Modifier.width(bw).height(56.dp).clickable(src, null) { if (Ui.tab != id) Haptic.tick(); if (Ui.tab == id && id == "library") Ui.libList = null; Ui.tab = id; Ui.detail.clear(); Ui.pf.clear() }, contentAlignment = Alignment.Center) {
                            Icon(ic, label, tint = tint, modifier = Modifier.size(28.dp).scale(sc))
                            if (id == "activity" && io.github.pablocousep.reelog.data.Social.unread() > 0) Box(Modifier.align(Alignment.Center).offset(x = 13.dp, y = (-12).dp).size(8.dp).clip(CircleShape).background(C.accent))
                        }
                    }
                }
            }
            SecBubble()
            }
        }
        SecMenu()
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
        // Aviso de versión nueva (APK de GitHub)
        UpdateBar(Modifier.align(Alignment.BottomCenter))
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
            properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = false),   // la app es oscura aunque el móvil esté en claro
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 8.dp).size(36.dp, 5.dp).clip(CircleShape).background(Color(0xFF48484A))) }) {
            NoGlass { AnimatedContent(s, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "sheet") { SheetBody(it) } }
        }
    }
    }
}

private val NAV = RoundedCornerShape(36.dp)

/** Las secciones: id, nombre e icono (SECS de la web) */
val SECS = listOf(Triple(io.github.pablocousep.reelog.data.Sec.CINE, "Cine y series", Ic.clap), Triple(io.github.pablocousep.reelog.data.Sec.ANIME, "Anime", Ic.torii),
    Triple(io.github.pablocousep.reelog.data.Sec.GAMES, "Videojuegos", Ic.pad), Triple(io.github.pablocousep.reelog.data.Sec.BOOKS, "Libros", Ic.book))

/** Burbuja junto a la barra (.secbub de la web): enseña las otras secciones, en triángulo o en cuadrado, y abre su menú */
@Composable
private fun SecBubble() {
    val others = SECS.filter { it.first != Ui.sec }
    // Al cambiar, los iconos nuevos entran girando y creciendo (secflip de la web); al abrir la app, ya están quietos
    val t = remember { Animatable(1f) }
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(Ui.sec) { if (first.value) first.value = false else { t.snapTo(0f); t.animateTo(1f, spring(dampingRatio = .55f, stiffness = 380f)) } }
    val sc by animateFloatAsState(if (Ui.secMenu) .92f else 1f, spring(dampingRatio = .6f, stiffness = 500f), label = "sbs")
    Box(Modifier.size(68.dp).scale(sc).press({ Haptic.tick(); Ui.secMenu = !Ui.secMenu }, .88f)
        .semantics { contentDescription = "Cambiar a " + others.joinToString(" o ") { it.second } }) {
        Box(Modifier.fillMaxSize().shadow(30.dp, NAV, ambientColor = Color.Black, spotColor = Color.Black)
            .glass(NAV, tint = Color(0x6B1E1E22), blur = 20.dp, sat = 1.4f, bright = .82f, hi = .22f)
            .background(Brush.verticalGradient(0f to Color(0x21FFFFFF), .34f to Color(0x08FFFFFF), .62f to Color.Transparent)), contentAlignment = Alignment.Center) {
            // Dónde va cada icono, desde el centro. Tres: en triángulo (arriba, a la derecha y abajo). Cuatro: en cuadrado
            val at = when (others.size) {
                3 -> listOf(-7f to -12.5f, 14.5f to 0f, -7f to 12.5f)
                4 -> listOf(-12.5f to -12.5f, 12.5f to -12.5f, -12.5f to 12.5f, 12.5f to 12.5f)
                else -> others.indices.map { (it - (others.size - 1) / 2f) * 28f to 0f }
            }
            others.forEachIndexed { i, (id, _, ic) ->
                Icon(ic, null, tint = SEC_COLOR[id]!!, modifier = Modifier.offset(at[i].first.dp, at[i].second.dp).size(if (others.size > 2) 20.dp else 23.dp).graphicsLayer {
                    val v = t.value; alpha = v.coerceIn(0f, 1f); rotationZ = -120f * (1f - v); scaleX = .3f + .7f * v; scaleY = scaleX
                })
            }
        }
    }
}

/** Menú de secciones (.secmenu de la web): sale encima de la burbuja con las otras; tocar fuera lo cierra */
@Composable
private fun BoxScope.SecMenu() {
    if (Ui.secMenu) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { Ui.secMenu = false } })
    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 82.dp).padding(horizontal = 14.dp).widthIn(max = 530.dp).fillMaxWidth()) {
        AnimatedVisibility(Ui.secMenu, Modifier.align(Alignment.BottomEnd),
            enter = fadeIn(tween(200)) + scaleIn(spring(dampingRatio = .62f, stiffness = 420f), initialScale = .92f, transformOrigin = TransformOrigin(1f, 1f)) + slideInVertically(tween(300)) { it / 12 },
            exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = .92f, transformOrigin = TransformOrigin(1f, 1f))) {
            Column(Modifier.widthIn(min = 200.dp).shadow(40.dp, MENU, ambientColor = Color.Black, spotColor = Color.Black)
                .glass(MENU, tint = Color(0xB81E1E22), blur = 24.dp, sat = 1.5f, hi = .2f, border = Color(0x24FFFFFF)).padding(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SECS.filter { it.first != Ui.sec }.forEach { (id, label, ic) ->
                    val c = SEC_COLOR[id]!!
                    Row(Modifier.clip(RoundedCornerShape(17.dp)).clickable { Haptic.tick(); Ui.pickSec(id) }.padding(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)
                        .semantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(c.copy(alpha = .2f)), contentAlignment = Alignment.Center) { Icon(ic, null, tint = c, modifier = Modifier.size(23.dp)) }
                        Text(label, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
}
private val MENU = RoundedCornerShape(24.dp)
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

/** Aviso de actualización, como el .updbar de la web: descargando → «Nueva versión de LogEmAll · Instalar». */
@Composable
private fun UpdateBar(mod: Modifier) {
    val upd = Native.updater ?: return
    val u = upd.ui
    var hidden by remember { mutableStateOf("") }
    LaunchedEffect(u.state, u.error) {
        if (upd.asked && (u.state == "none" || u.state == "error")) {
            upd.asked = false; Ui.show(if (u.state == "none") "Tienes la última versión" else "No se pudo comprobar: ${u.error.ifEmpty { "sin conexión" }}")
        }
        if (u.state == "ready" && u.error.isNotEmpty()) Ui.show("No se pudo instalar: ${u.error}")
    }
    val vis = (u.state == "downloading" || u.state == "ready" || u.state == "installing") && hidden != "${u.remote}${u.state}" && Onb.step == null
    AnimatedVisibility(vis, mod.navigationBarsPadding().padding(bottom = 98.dp, start = 14.dp, end = 14.dp),
        enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
        Row(Modifier.widthIn(max = 440.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
            .glass(RoundedCornerShape(24.dp), tint = Color(0xD1242428), border = Color(0x24FFFFFF), blur = 22.dp, sat = 1.6f)
            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(C.accent), contentAlignment = Alignment.Center) {
                Icon(if (u.state == "ready") Ic.spark else Ic.cloud, null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                when (u.state) {
                    "ready" -> { Text("Nueva versión de LogEmAll", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold); Text("Lista para instalar", color = C.dim, fontSize = 13.sp) }
                    "installing" -> { Text("Instalando…", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold); Text("Confirma en la ventana de Android", color = C.dim, fontSize = 13.sp) }
                    else -> {
                        Text("Descargando la nueva versión", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                        Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x1FFFFFFF))) {
                            Box(Modifier.fillMaxWidth(u.progress / 100f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(C.accent))
                        }
                    }
                }
            }
            if (u.state == "ready") Text("Instalar", color = Color.Black, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).clickable { upd.install() }.padding(horizontal = 15.dp, vertical = 10.dp))
            Box(Modifier.size(32.dp).clip(CircleShape).clickable { hidden = "${u.remote}${u.state}" }, contentAlignment = Alignment.Center) {
                Icon(Ic.x, "Ocultar", tint = C.faint, modifier = Modifier.size(16.dp))
            }
        }
    }
}
