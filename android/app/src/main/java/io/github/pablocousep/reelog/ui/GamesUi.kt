package io.github.pablocousep.reelog.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.*
import kotlinx.coroutines.delay

/** Color de cada sección (chips, botones activos, pestaña) */
val SEC_COLOR = mapOf(Sec.CINE to Color(0xFFFF453A), Sec.GAMES to Color(0xFF30D158))
private val SECS = listOf(Triple(Sec.CINE, "Cine y series", Ic.clap), Triple(Sec.GAMES, "Videojuegos", Ic.pad))

/** Fila de secciones (arriba de Inicio, Biblioteca y Mis juegos): cada una con su color */
@Composable
fun SecChips(modifier: Modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)) {
    Bus.rev.intValue
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SECS.forEach { (id, label, ic) ->
            val on = Ui.sec == id; val col = SEC_COLOR[id]!!
            val bg by animateColorAsState(if (on) col.copy(alpha = .2f) else Color(0x12FFFFFF), tween(250), label = "secb")
            val fg by animateColorAsState(if (on) col else C.dim, tween(250), label = "secf")
            Row(Modifier.clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, if (on) col.copy(alpha = .45f) else Color(0x1AFFFFFF), RoundedCornerShape(18.dp))
                .clickable { Ui.pickSec(id) }.padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(ic, null, tint = fg, modifier = Modifier.size(16.dp))
                Text(label, color = if (on) Color.White else C.dim, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

private val PILL = RoundedCornerShape(21.dp)

/* ======================= INICIO de Videojuegos ======================= */

@Composable
fun GamesHome() {
    Bus.rev.intValue
    val state = rememberLazyListState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Ui.focusSearch) { if (Ui.focusSearch > 0) { delay(150); try { focus.requestFocus() } catch (e: Exception) { } } }
    LaunchedEffect(Unit) { Games.loadHome() }
    LaunchedEffect(Games.q) { val s = Games.q; if (s.isNotBlank()) { delay(380); Games.search(s) } else Games.results = emptyList() }
    val searching = Games.q.isNotBlank()
    TabPage(state, top = {
        TopBar(mid = {
            Row(Modifier.weight(1f).height(42.dp).glass(PILL, tint = Color(0x612C2C30), fallback = Color(0xFF161616), border = Color(0x21FFFFFF), blur = 14.dp, sat = 1f, bright = .58f, hi = .16f).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.search, null, tint = Color(0xFFD1D1D6), modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(start = 10.dp)) {
                    if (Games.q.isEmpty()) Text("Buscar videojuegos…", color = Color(0xFF8E8E93), fontSize = 16.sp, maxLines = 1)
                    BasicTextField(Games.q, { Games.q = it; if (it.isNotBlank()) Games.searching = true }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth().focusRequester(focus))
                }
                if (searching) Icon(Ic.x, null, tint = C.dim, modifier = Modifier.size(18.dp).press({ Games.q = "" }))
            }
        }, right = { IconBtn(Ic.gear, { Ui.sheet = Sheet.Settings }) })
    }) {
        item { SecChips() }
        item { GamesTop() }
        val f: (List<Title>) -> List<Title> = { l -> if (Ui.gmf && Store.myGPlat.isNotEmpty()) l.filter { GPlat.playable(it) } else l }
        if (searching) {
            val r = f(Games.results)
            when {
                Games.searching && Games.results.isEmpty() -> item { Spin() }
                Games.err.isNotEmpty() && Games.results.isEmpty() -> item { GamesErr() }
                Games.results.isEmpty() -> item { MiniEmpty(Ic.search, "Sin resultados para «${Games.q.trim()}».") }
                r.isEmpty() -> item { MiniEmpty(Ic.search, "Nada de «${Games.q.trim()}» en tus plataformas.") }
                else -> { item { SubHead("${r.size} ${if (r.size == 1) "juego" else "juegos"}${if (r.size < Games.results.size) " en tus plataformas" else ""}") }; item { Grid(r, Ui::open, Act::quickAdd) } }
            }
            return@TabPage
        }
        val playing = Store.gamesIn("playing"); val pend = Store.gamesIn("pending").reversed()
        if (playing.isNotEmpty()) { item { SectionTitle("Jugando ahora") { Ui.tab = "games" } }; item { Rail(playing, Ui::open, Act::quickAdd) } }
        if (pend.isNotEmpty()) { item { SectionTitle("Pendientes de jugar") { Ui.libList = "watchlist"; Ui.tab = "library" } }; item { Rail(pend, Ui::open, Act::quickAdd) } }
        if (Games.popular.isEmpty()) {
            item { if (Games.loading) Spin() else if (Games.err.isNotEmpty()) GamesErr() }
            return@TabPage
        }
        val today = Dates.today()
        val pop = f(Games.popular); val up = f(Games.upcoming.filter { it.date >= today }); val top = f(Games.top)
        if (pop.isNotEmpty()) { item { SectionTitle("Populares ahora") }; item { Rail(pop, Ui::open, Act::quickAdd) } }
        if (up.isNotEmpty()) { item { SectionTitle("Próximos lanzamientos") { Ui.gameTab = "b"; Ui.tab = "games" } }; item { Rail(up, Ui::open, Act::quickAdd) } }
        if (top.isNotEmpty()) { item { SectionTitle("Lo mejor del año") }; item { Rail(top, Ui::open, Act::quickAdd) } }
        item { Text("Datos de videojuegos: IGDB.com", color = C.faint, fontSize = 11.5.sp, modifier = Modifier.padding(16.dp)) }
    }
}

/** Bajo las secciones: aviso para elegir dónde juegas o, si ya lo has hecho, «Solo en mis plataformas» */
@Composable
private fun GamesTop() {
    Bus.rev.intValue
    if (Store.myGPlat.isEmpty()) {
        if (Store.gpSkip) return
        val sh = RoundedCornerShape(18.dp)
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).fillMaxWidth().clip(sh).background(Color(0x1F30D158)).border(1.dp, Color(0x4030D158), sh).padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(C.green), contentAlignment = Alignment.Center) { Icon(Ic.pad, null, tint = Color.Black, modifier = Modifier.size(22.dp)) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("¿Dónde juegas?", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                Text("Elige tus consolas y tiendas y verás qué puedes jugar.", color = C.dim, fontSize = 12.5.sp, lineHeight = 16.sp)
            }
            Text("Elegir", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.press({ Ui.sheet = Sheet.GPlats }, .92f).clip(RoundedCornerShape(11.dp)).background(Color.White).padding(horizontal = 13.dp, vertical = 8.dp))
            Icon(Ic.x, "Ahora no", tint = C.faint, modifier = Modifier.padding(start = 4.dp).size(30.dp).press({ Store.gpSkip = true; Store.save() }).padding(7.dp))
        }
        return
    }
    val on = Ui.gmf
    val bg by animateColorAsState(if (on) Color(0x2430D158) else C.elev, tween(250), label = "gmf")
    Row(Modifier.padding(start = 16.dp, bottom = 8.dp).clip(CircleShape).background(bg).border(1.dp, if (on) Color(0x8030D158) else C.line, CircleShape)
        .clickable { Ui.saveGmf(!on) }.padding(horizontal = 13.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(15.dp).clip(CircleShape).background(if (on) C.green else Color.Transparent).border(1.5.dp, if (on) C.green else C.dim, CircleShape), contentAlignment = Alignment.Center) {
            if (on) Icon(Ic.check, null, tint = Color.Black, modifier = Modifier.size(9.dp))
        }
        Text("Solo en mis plataformas", color = if (on) Color.White else C.dim, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 7.dp))
    }
}

@Composable
fun GamesErr() {
    Bus.rev.intValue
    if (Games.err == "sin_claves") MiniEmpty(Ic.info, "Los videojuegos estarán disponibles muy pronto.")
    else Offline { Cloud0.launch { Games.loadHome(true); if (Games.q.isNotBlank()) Games.search(Games.q) } }
}

/* ======================= MIS JUEGOS (pestaña) ======================= */

@Composable
fun GamesScreen() {
    Bus.rev.intValue
    val playing = Store.gamesIn("playing"); val pend = Store.gamesIn("pending").reversed()
    val all = Store.gamesIn("done").sortedByDescending { Store.watchedAt[it.key].orEmpty() }; val dropped = Store.gamesIn("dropped")
    val done = all.filter { !Store.gameEnd(it) }; val played = all.filter { Store.gameEnd(it) }
    LaunchedEffect(Ui.gameTab) { if (Ui.gameTab == "b") Games.loadHome() }
    TabPage {
        item { PageTitle("Juegos") }
        item { SecChips(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) }
        item { Segmented(listOf("a" to "Mis juegos", "b" to "Calendario"), Ui.gameTab, { Ui.gameTab = it }) }
        if (Ui.gameTab == "a") {
            if (playing.isEmpty() && pend.isEmpty() && all.isEmpty() && dropped.isEmpty()) item {
                EmptyState(Games.popular, Ic.pad, "Aún no tienes juegos", "Busca un juego y márcalo como pendiente, jugando o terminado. Aquí verás en qué estás y lo que te queda.", "Explorar juegos") { Ui.tab = "home"; Ui.focusSearch++ }
            }
            if (playing.isNotEmpty()) { item { SubHead("Jugando · ${playing.size}", "Toca ✓ al terminarlo") }; items(playing, key = { "p" + it.key }) { GameRow(it) } }
            if (pend.isNotEmpty()) { item { GHead("Pendientes · ${pend.size}") }; items(pend, key = { "w" + it.key }) { GameRow(it) } }
            if (done.isNotEmpty()) item {
                GHead("Terminados · ${done.size}")
                Group(inset = 72.dp) { done.take(15).forEach { m ->
                    ActRow(m, null, m.title, Store.watchedAt[m.key]?.let { "Terminado el ${Dates.shortW(it)}" } ?: "Terminado", Store.ratings[m.key]?.let { "★ $it" })
                } }
            }
            if (played.isNotEmpty()) item {
                GHead("Jugados · ${played.size}")
                Group(inset = 72.dp) { played.take(15).forEach { m -> ActRow(m, null, m.title, gameSub(m).ifEmpty { "Jugado" }, Store.ratings[m.key]?.let { "★ $it" }) } }
            }
            if (dropped.isNotEmpty()) item {
                GHead("Abandonados · ${dropped.size}")
                Group(inset = 72.dp) { dropped.forEach { m -> ActRow(m, null, m.title, gameSub(m)) } }
            }
        } else item {
            val today = Dates.today()
            val mine = (Store.gamesIn("pending") + playing).filter { it.date.isNotEmpty() && it.date >= today }.sortedBy { it.date }.map { Triple(it.date, it, "Lanzamiento") }
            val seen = mine.map { it.second.key }.toSet()
            CalBlock("De tus juegos", mine, "Ninguno de tus juegos tiene lanzamiento próximo.", Ui::open)
            if (Games.upcoming.isEmpty() && Games.loading) { GHead("Próximos lanzamientos"); Spin() }
            else CalBlock("Próximos lanzamientos", Games.upcoming.filter { it.date >= today && it.key !in seen }.take(25).map { Triple(it.date, it, gameSub(it).ifEmpty { "Lanzamiento" }) }, "Sin lanzamientos próximos.", Ui::open)
        }
    }
}

/** «PS5 · PC · Nintendo» */
fun gameSub(m: Title): String = (listOfNotNull(Store.gamePlat(m.key).ifEmpty { null }) + m.platforms).distinct().take(3).joinToString(" · ")

@Composable
private fun GameRow(m: Title) {
    Bus.rev.intValue
    val st = Store.gameState(m.key); val today = Dates.today(); val fut = m.date.isNotEmpty() && m.date > today
    CardRow({ Ui.open(m.key) }) {
        Thumb(m)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(m.title, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (fut) "Sale el ${Dates.short(m.date)}" else listOf(m.year, gameSub(m)).filter { it.isNotEmpty() }.joinToString(" · "), color = C.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            Text(if (fut) Dates.inDays(m.date) else m.genres.take(2).joinToString(" · "), color = C.faint, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (st == "playing") CheckCircle { Act.gameState(m.key, "done") }
        else if (st == "pending" && !fut) Box(Modifier.size(40.dp).press({ Act.gameState(m.key, "playing") }, .82f).clip(CircleShape).background(Color(0x14FFFFFF)).border(1.dp, Color(0x24FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Ic.play, null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

/* ======================= FICHA del juego ======================= */

/** Estado del juego: Pendiente, Jugando, Terminado (botones grandes) */
@Composable
fun GameActions(m: Title) {
    Bus.rev.intValue
    val k = m.key; val st = Store.gameState(k); val fav = k in Store.favorites; val r = Store.ratings[k] ?: 0; val nl = Store.inList(k)
    Row(Modifier.padding(top = 6.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StateBtn(Modifier.weight(1f), if (st == "pending") Ic.check else Ic.bookmark, "Pendiente", st == "pending") { Act.gameState(k, "pending") }
        StateBtn(Modifier.weight(1f), Ic.pad, "Jugando", st == "playing") { Act.gameState(k, "playing") }
        if (Store.gameEnd(m)) StateBtn(Modifier.weight(1f), Ic.checks, "Jugado", st == "done") { Act.gameState(k, "done") }
        else StateBtn(Modifier.weight(1f), Ic.trophy, if (st == "done") (Store.watchedAt[k]?.let { Dates.shortW(it) } ?: "Terminado") else "Terminado", st == "done") { Act.gameState(k, "done") }
    }
    Row(Modifier.padding(bottom = 18.dp).fillMaxWidth()) {
        QuickG(Modifier.weight(1f), Ic.heartF, "Favorito", fav, C.accent) { Act.fav(k) }
        QuickG(Modifier.weight(1f), Ic.list, if (nl == 0) "Listas" else if (nl == 1) "En 1 lista" else "En $nl listas", nl > 0) { Ui.sheet = Sheet.Pick(k) }
        QuickG(Modifier.weight(1f), Ic.star, if (r > 0) "$r de 5" else "Valorar", r > 0, Color(0xFFC79300)) { Ui.sheet = Sheet.Rate(k) }
        QuickG(Modifier.weight(1f), Ic.x, if (st == "dropped") "Abandonado" else "Abandonar", st == "dropped") { Act.gameState(k, "dropped") }
    }
}

@Composable
private fun StateBtn(mod: Modifier, ic: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val sh = RoundedCornerShape(20.dp)
    val bg by animateColorAsState(if (on) Color.White else Color(0x14FFFFFF), tween(300), label = "gb")
    val fg by animateColorAsState(if (on) Color.Black else Color.White, tween(300), label = "gf")
    Column(mod.height(66.dp).press(onClick, .95f).clip(sh).background(bg).border(1.dp, if (on) Color.White else Color(0x24FFFFFF), sh).topLight(if (on) 0f else .16f, sh),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(ic, null, tint = if (on) Color(0xFF1E9E48) else fg, modifier = Modifier.size(21.dp))
        Text(label, color = fg, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp, start = 4.dp, end = 4.dp))
    }
}

@Composable
private fun QuickG(mod: Modifier, ic: ImageVector, label: String, on: Boolean, col: Color = Color.White, onClick: () -> Unit) {
    Column(mod.press(onClick, .88f), horizontalAlignment = Alignment.CenterHorizontally) {
        val bg by animateColorAsState(if (on) Color.White else Color(0x14FFFFFF), tween(300), label = "qg")
        Box(Modifier.size(58.dp).clip(CircleShape).background(bg).border(1.dp, if (on) Color.White else Color(0x21FFFFFF), CircleShape).topLight(if (on) 0f else .16f, CircleShape), contentAlignment = Alignment.Center) {
            Icon(ic, null, tint = if (on) (if (col == Color.White) Color.Black else col) else Color.White, modifier = Modifier.size(24.dp))
        }
        Text(label, color = if (on) Color.White else Color(0xFFC7C7CC), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp), maxLines = 1)
    }
}

/** Plataformas (la tuya se elige tocándola), duración, capturas y datos del estudio */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.GameInfo(m: Title) {
    Bus.rev.intValue
    val k = m.key; val st = Store.gameState(k); val mine = Store.gamePlat(k); val end = Store.gameEnd(m)
    val sto = m.stores.filter { m.links[it] != null && GPlat.STORE.containsKey(it) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    if (m.platforms.isNotEmpty() || sto.isNotEmpty()) Block(if (st.isNotEmpty()) "Dónde jugar · toca dónde lo juegas" else "Dónde jugar") {
        val own = GPlat.onMine(m)
        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                Store.myGPlat.isEmpty() -> {
                    Icon(Ic.pad, null, tint = C.dim, modifier = Modifier.size(16.dp))
                    Text("¿Dónde juegas? ", color = C.dim, fontSize = 13.5.sp, modifier = Modifier.padding(start = 8.dp))
                    Text("Elige tus plataformas", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                        modifier = Modifier.clickable { Ui.sheet = Sheet.GPlats })
                }
                own.isNotEmpty() -> {
                    Icon(Ic.check, null, tint = C.green, modifier = Modifier.size(16.dp))
                    Text("Lo puedes jugar en ${GPlat.and(own.map { GPlat.BY[it]!!.name })}", color = C.green, fontSize = 13.5.sp, modifier = Modifier.padding(start = 8.dp))
                }
                else -> {
                    Icon(Ic.x, null, tint = C.dim, modifier = Modifier.size(16.dp))
                    Text("No está en tus plataformas", color = C.dim, fontSize = 13.5.sp, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        if (m.platforms.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            m.platforms.forEach { p ->
                val on = p == mine; val my = GPlat.mine(m, p)
                Row(Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) Color.White else C.elev).border(1.dp, if (on) Color.White else if (my) Color(0x9930D158) else C.line, RoundedCornerShape(9.dp))
                    .clickable(enabled = st.isNotEmpty()) { Store.setGamePlat(k, if (on) "" else p); Store.save() }.padding(horizontal = 11.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p, color = if (on) Color.Black else if (my) Color.White else C.dim, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    if (my) Box(Modifier.padding(start = 7.dp).size(6.dp).clip(CircleShape).background(if (on) Color(0xFF0A8A32) else C.green))
                }
            }
        }
        if (sto.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sto.forEach { id ->
                val (name, col) = GPlat.STORE[id]!!; val my = id in Store.myGPlat
                Row(Modifier.clip(RoundedCornerShape(11.dp)).background(C.elev).border(1.dp, if (my) Color(0x9930D158) else C.line, RoundedCornerShape(11.dp))
                    .clickable { try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(m.links[id]))) } catch (e: Exception) { } }
                    .padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(RoundedCornerShape(3.dp)).background(Color(col)))
                    Text(name, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
                    Icon(Ic.chev, null, tint = C.faint, modifier = Modifier.padding(start = 4.dp).size(11.dp))
                }
            }
        }
    }
    if (end) Block("Cuánto dura") { Text("No tiene final: es para jugar sin acabarlo. En vez de «Terminado», márcalo como «Jugado».", color = C.dim, fontSize = 13.5.sp, lineHeight = 19.sp) }
    else m.ttb?.let { (h, n, c) ->
        Block("Cuánto dura") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Historia" to h, "Con extras" to n, "Al 100 %" to c).filter { it.second > 0 }.forEach { (l, v) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0x0EFFFFFF)).padding(vertical = 11.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$v h", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text(l, color = C.faint, fontSize = 11.5.sp)
                    }
                }
            }
        }
    }
    val info = listOf("Desarrolla" to m.dev, "Distribuye" to m.pub, "Saga" to m.saga, "Modos" to m.modes.joinToString(", "),
        "Lanzamiento" to (if (m.date.isNotEmpty()) Dates.full(m.date) else "")).filter { it.second.isNotEmpty() }
    Block("Ficha") {
        Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x0AFFFFFF)).padding(horizontal = 14.dp, vertical = 4.dp)) {
            info.forEach { (l, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Text(l, color = C.faint, fontSize = 13.5.sp, modifier = Modifier.width(104.dp))
                    Text(v, color = Color.White, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                }
            }
            // Si nos equivocamos con el final, el usuario lo corrige aquí
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Final", color = C.faint, fontSize = 13.5.sp, modifier = Modifier.width(104.dp))
                Text(if (end) "Sin final" else "Tiene final", color = Color.White, fontSize = 13.5.sp)
                Text(if (end) "¿Sí tiene final?" else "¿No tiene final?", color = C.faint, fontSize = 12.5.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    modifier = Modifier.padding(start = 10.dp).clickable { Store.toggleGameEnd(m); Store.save(); Ui.show(if (Store.gameEnd(m)) "Marcado como juego sin final" else "Marcado como juego con final") })
            }
        }
    }
}

@Composable
fun GameShots(m: Title) {
    if (m.shots.isEmpty()) return
    H4("Capturas", Modifier.padding(start = 16.dp, top = 6.dp))
    LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(m.shots) { u -> Box(Modifier.width(260.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(C.elev)) { Img(u, Modifier.fillMaxSize()) } }
    }
}
