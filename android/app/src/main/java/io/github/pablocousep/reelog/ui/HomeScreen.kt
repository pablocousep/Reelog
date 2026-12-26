package io.github.pablocousep.reelog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.Bus
import io.github.pablocousep.reelog.data.Explore
import io.github.pablocousep.reelog.data.Store
import io.github.pablocousep.reelog.data.Tmdb
import io.github.pablocousep.reelog.data.cap
import kotlinx.coroutines.delay
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch

@Composable
fun TopBar(mid: @Composable RowScope.() -> Unit = { SearchPill() }, right: @Composable RowScope.() -> Unit = {
    if (Ui.sec != io.github.pablocousep.reelog.data.Sec.GAMES && Ui.sec != io.github.pablocousep.reelog.data.Sec.BOOKS) IconBtn(Ic.chart, { Ui.sheet = Sheet.Stats })
    IconBtn(Ic.gear, { Ui.sheet = Sheet.Settings })
}) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    TopRow {
        Avatar { openMyProfile() }
        mid(); right()
    }
}

/** Barra superior fija: oscurece lo que pasa por debajo y lleva los botones de cristal */
@Composable
fun TopRow(content: @Composable RowScope.() -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color(0x8C000000), .7f to Color(0x4D000000), 1f to Color.Transparent)).statusBarsPadding().height(TOP_H).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

private val PILL = RoundedCornerShape(21.dp)

@Composable
fun RowScope.SearchPill() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Row(Modifier.weight(1f).height(42.dp).press({ Ui.tab = "home"; Ui.focusSearch++ }, .97f).glass(PILL, tint = Color(0x612C2C30), fallback = Color(0xFF161616), border = Color(0x21FFFFFF), blur = 14.dp, sat = 1f, bright = .58f, hi = .16f).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.search, null, tint = Color(0xFFD1D1D6), modifier = Modifier.size(20.dp))
        Text("Buscar", color = Color(0xFF8E8E93), fontSize = 16.sp, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
fun HomeScreen() {
    Bus.rev.intValue
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    val exploring = Explore.exploring
    val live = Tmdb.mode == "live"
    val focus = remember { FocusRequester() }
    LaunchedEffect(Ui.focusSearch) { if (Ui.focusSearch > 0) { delay(150); try { focus.requestFocus() } catch (e: Exception) { } } }

    // Recarga de Explorar al cambiar búsqueda, género o filtros (con pausa al escribir)
    LaunchedEffect(Explore.q, Explore.genre, Explore.f, live) { if (live) { delay(if (Explore.q.isNotBlank()) 380 else 0); Explore.load(true) } }
    LaunchedEffect(live, Store.ratings.size, Store.favorites.size, Store.watched.size) { if (live) Tmdb.loadRecs() }
    // El destacado llega después de pintar la lista: si se está arriba del todo, que se vea (no quedarse anclado en «Continuar viendo»)
    val hasHero = Tmdb.trending.isNotEmpty()
    LaunchedEffect(hasHero) { if (hasHero && state.firstVisibleItemIndex <= 1) state.scrollToItem(0) }
    // Scroll infinito
    val nearEnd by remember { derivedStateOf { val l = state.layoutInfo; (l.visibleItemsInfo.lastOrNull()?.index ?: 0) >= l.totalItemsCount - 4 } }
    LaunchedEffect(nearEnd, Explore.items.size) { if (nearEnd && live && !Explore.loading && !Explore.atEnd && Explore.items.isNotEmpty()) Explore.load(false) }

    TabPage(state, top = {
            TopBar(mid = {
                Row(Modifier.weight(1f).height(42.dp).glass(PILL, tint = Color(0x612C2C30), fallback = Color(0xFF161616), border = Color(0x21FFFFFF), blur = 14.dp, sat = 1f, bright = .58f, hi = .16f).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(Ic.search, null, tint = Color(0xFFD1D1D6), modifier = Modifier.size(20.dp))
                    Box(Modifier.weight(1f).padding(start = 10.dp)) {
                        if (Explore.q.isEmpty()) Text("Buscar…", color = Color(0xFF8E8E93), fontSize = 16.sp, maxLines = 1)
                        BasicTextField(Explore.q, { Explore.q = it }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth().focusRequester(focus))
                    }
                    if (exploring) Icon(Ic.x, null, tint = C.dim, modifier = Modifier.size(18.dp).press({ Explore.q = ""; Explore.genre = null; Explore.f = io.github.pablocousep.reelog.data.Filters() }))
                }
            }, right = {
                IconBtn(Ic.sliders, { Ui.sheet = Sheet.Filters }, badge = Explore.f.count)
                // Las novedades de lo que sigues: campana con punto si hay sin leer
                IconBtn(Ic.bell, { Ui.sheet = Sheet.News }, dot = io.github.pablocousep.reelog.data.News.unread() > 0)
                IconBtn(Ic.gear, { Ui.sheet = Sheet.Settings })
            })
    }) {
        val loading = Tmdb.mode == "load"
        if (!exploring) homeBlocks(live, loading)
        if (live) exploreItems()
        else if (!loading) item { Offline { scope.launch { reconnect() } } }
        else if (exploring) item(key = "load") { Loader(true) }
    }
}

suspend fun reconnect() {
    if (Tmdb.connect()) Ui.show("Conectado")
}

@Composable
fun Offline(onRetry: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Ic.info, null, tint = C.dim, modifier = Modifier.size(40.dp))
        Text("Sin conexión", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp))
        Text("No se puede conectar con el catálogo. Revisa la conexión a internet.", color = C.dim, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Btn("Ajustes", ghost = true) { Ui.sheet = Sheet.Settings }; Btn("Reintentar", onClick = onRetry)
        }
    }
}

private fun LazyListScope.homeBlocks(live: Boolean, loading: Boolean) {
    val on = Store.home.filter { it.on }.map { it.id }
    val cont = if ("cont" in on) Store.followedIn(Ui.sec).filter { it.seasons != null && Store.nextEp(it) != null && Store.watchedCount(it.key) > 0 }.take(3) else emptyList()
    val wl = if ("wl" in on) Store.watchlist.filter { io.github.pablocousep.reelog.data.Sec.of(it) == Ui.sec }.mapNotNull { Store.item(it) }.reversed() else emptyList()
    val solo = cont.isEmpty() && wl.isEmpty()
    on.forEach { id ->
        when (id) {
            // Mientras carga, la mascota ocupa el sitio del destacado: al llegar, lo de debajo no se mueve
            "hero" -> { val h = Tmdb.trending.firstOrNull(); if (loading || h != null) item(key = "hero") { Crossfade(if (loading) null else h, animationSpec = tween(350), label = "destacado") { x -> if (x == null) Loader(solo) else Hero(x) } } }
            "cont" -> if (cont.isNotEmpty()) item(key = "cont") {
                Column { SectionTitle("Continuar viendo") { Ui.tab = "progress" }; cont.forEach { SeriesRow(it, Ui::open, Act::markNext) } }
            }
            "wl" -> {
                if (wl.isNotEmpty()) item(key = "wl") { Column { SectionTitle("Pendiente de ver") { Ui.tab = "library"; Ui.libList = "watchlist" }; Rail(wl, Ui::open, Act::quickAdd) } }
            }
            "rec" -> if (live) {
                val l = Tmdb.recs.filter { it.key !in Store.watched && it.key !in Store.watchlist }
                if (l.isNotEmpty()) item(key = "rec") { Column { SectionTitle("Para ti", "según lo que ves y valoras"); Rail(l, Ui::open, Act::quickAdd) } }
            }
            "trend" -> if (live && Tmdb.trending.size > 1) item(key = "trend") { Column { SectionTitle(if (Ui.sec == io.github.pablocousep.reelog.data.Sec.ANIME) "En emisión" else "Tendencias") { Explore.genre = null; Explore.f = io.github.pablocousep.reelog.data.Filters(sort = "popular") }; Rail(Tmdb.trending.drop(1), Ui::open, Act::quickAdd) } }
            "movies" -> if (live && Tmdb.movies.isNotEmpty()) item(key = "movies") { Column { SectionTitle(if (Ui.sec == io.github.pablocousep.reelog.data.Sec.ANIME) "Películas de anime" else "Películas populares") { Explore.f = io.github.pablocousep.reelog.data.Filters(type = "movie") }; Rail(Tmdb.movies, Ui::open, Act::quickAdd) } }
            "series" -> if (live && Tmdb.series.isNotEmpty()) item(key = "series") { Column { SectionTitle("Series que arrasan") { Explore.f = io.github.pablocousep.reelog.data.Filters(type = "tv") }; Rail(Tmdb.series, Ui::open, Act::quickAdd) } }
        }
    }
    if (loading && "hero" !in on) item(key = "load") { Loader(solo) }
    if (live) item(key = "exh") { SectionTitle("Explorar") }
}

/** Banner grande del destacado (también el del juego del momento en Videojuegos) */
@Composable
fun Hero(h: io.github.pablocousep.reelog.data.Title, tag: String = "DESTACADO DE LA SEMANA") {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp).fillMaxWidth().aspectRatio(16f / 10f).press({ Ui.open(h.key) }, .98f).clip(RoundedCornerShape(24.dp)).background(grad(h.key))) {
        Img(h.backdrop, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color(0xE0000000))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Text(tag, color = C.dim, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text(h.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 26.4.sp, letterSpacing = (-.4).sp, modifier = Modifier.padding(top = 4.dp, bottom = 5.dp))
            val r = io.github.pablocousep.reelog.data.Imdb.of(h.key)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                listOfNotNull(h.year, h.genres.take(2).joinToString(" / ").ifEmpty { cap(h.type) }, r?.let { "IMDb $it" }).forEachIndexed { i, x ->
                    if (i > 0) Text("·", color = Color(0xFFC7C7CC), fontSize = 12.5.sp)
                    Text(x, color = Color(0xFFC7C7CC), fontSize = 12.5.sp)
                }
            }
        }
    }
}

private fun LazyListScope.exploreItems() {
    item(key = "chips") {
        val gs = Explore.genreList()
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            item { Chip("Todo", Explore.genre == null) { Explore.genre = null } }
            items(gs) { g -> Chip(g, Explore.genre == g) { Explore.genre = if (Explore.genre == g) null else g } }
        }
    }
    item(key = "exhead") {
        // Buscando en Cine algo que es anime (o al revés): botón para verlo en la otra sección
        val o = if (Ui.sec == io.github.pablocousep.reelog.data.Sec.ANIME) io.github.pablocousep.reelog.data.Sec.CINE else io.github.pablocousep.reelog.data.Sec.ANIME
        if (Explore.q.isNotBlank() && Explore.other > 0) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Explore.label(), color = C.dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
            OtherSecBtn(o)
        } else SubHead(Explore.label())
    }
    val rows = Explore.items.chunked(3)
    items(rows.size, key = { "r$it" }) { i ->
        Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            rows[i].forEach { m -> PosterCard(m, Modifier.weight(1f), Ui::open, Act::quickAdd) }
            repeat(3 - rows[i].size) { Spacer(Modifier.weight(1f)) }
        }
    }
    item(key = "exfoot") {
        when {
            Explore.error != null -> Offline { Cloud0.launch { Explore.load(true) } }
            Explore.loading -> Spin()
            Explore.items.isEmpty() && Explore.atEnd && Explore.q.isNotBlank() && Explore.other > 0 -> {
                val o = if (Ui.sec == io.github.pablocousep.reelog.data.Sec.ANIME) io.github.pablocousep.reelog.data.Sec.CINE else io.github.pablocousep.reelog.data.Sec.ANIME
                Column(Modifier.fillMaxWidth().padding(top = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (o == io.github.pablocousep.reelog.data.Sec.ANIME) Ic.torii else Ic.clap, null, tint = C.dim, modifier = Modifier.size(40.dp))
                    Text("Lo que buscas está en ${secName(o)}.", color = C.dim, fontSize = 15.sp, modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
                    OtherSecBtn(o)
                }
            }
            Explore.items.isEmpty() && Explore.atEnd -> EmptyState(emptyList(), Ic.search, "Sin resultados", "Prueba otro título o cambia los filtros.")
            Explore.atEnd && Explore.page > 1 -> Text("Has llegado al final.", color = C.faint, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(20.dp))
        }
    }
}

fun secName(s: String) = when (s) { io.github.pablocousep.reelog.data.Sec.ANIME -> "Anime"; io.github.pablocousep.reelog.data.Sec.GAMES -> "Videojuegos"; io.github.pablocousep.reelog.data.Sec.BOOKS -> "Libros"; else -> "Cine y series" }

/** «Ver en Anime» / «Ver en Cine y series»: lleva la búsqueda a la otra sección */
@Composable
private fun OtherSecBtn(o: String) = Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x12FFFFFF)).border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(20.dp))
    .press({ Haptic.tick(); Ui.pickSec(o) }, .95f).padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(if (o == io.github.pablocousep.reelog.data.Sec.ANIME) Ic.torii else Ic.clap, null, tint = SEC_COLOR[o]!!, modifier = Modifier.size(15.dp))
    Text("Ver en ${secName(o)}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
}

/** Atajo para lanzar corrutinas fuera de un composable */
object Cloud0 { fun launch(b: suspend () -> Unit) { io.github.pablocousep.reelog.data.Cloud.scope.launch { b() } } }
