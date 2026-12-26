package io.github.pablocousep.reelog.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.*
import kotlinx.coroutines.delay

/** Color de Libros (como en la web) */
val BOOK = Color(0xFFFF9F0A)
private val PILL = RoundedCornerShape(21.dp)

/* ======================= INICIO de Libros ======================= */

@Composable
fun BooksHome() {
    Bus.rev.intValue
    val state = rememberLazyListState()
    val focus = remember { FocusRequester() }
    val bf = Ui.bf
    LaunchedEffect(Ui.focusSearch) { if (Ui.focusSearch > 0) { delay(150); try { focus.requestFocus() } catch (e: Exception) { } } }
    LaunchedEffect(Unit) { Books.loadHome() }
    LaunchedEffect(Books.q) { val s = Books.q; if (s.isNotBlank()) { delay(380); Books.search(s) } else Books.results = emptyList() }
    LaunchedEffect(bf) { if (bf.count > 0 && Books.br.isEmpty() && !Books.brEnd) { Books.browse(bf); state.scrollToItem(0) } }
    val searching = Books.q.isNotBlank()
    TabPage(state, top = {
        TopBar(mid = {
            Row(Modifier.weight(1f).height(42.dp).glass(PILL, tint = Color(0x612C2C30), fallback = Color(0xFF161616), border = Color(0x21FFFFFF), blur = 14.dp, sat = 1f, bright = .58f, hi = .16f).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.search, null, tint = Color(0xFFD1D1D6), modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f).padding(start = 10.dp)) {
                    if (Books.q.isEmpty()) Text("Buscar libros…", color = Color(0xFF8E8E93), fontSize = 16.sp, maxLines = 1)
                    BasicTextField(Books.q, { Books.q = it; if (it.isNotBlank()) Books.searching = true }, singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 16.sp), cursorBrush = SolidColor(Color.White),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth().focusRequester(focus))
                }
                if (searching) Icon(Ic.x, null, tint = C.dim, modifier = Modifier.size(18.dp).press({ Books.q = "" }))
            }
        }, right = {
            IconBtn(Ic.sliders, { Ui.sheet = Sheet.BFilters }, badge = bf.count)
            IconBtn(Ic.gear, { Ui.sheet = Sheet.Settings })
        })
    }) {
        // Tipo, siempre a mano (y el género elegido, para quitarlo)
        item(key = "bchips") {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                items(BFilters.TYPES, key = { it.first }) { (v, l) -> Chip(l, bf.t == v) { Ui.saveBf(bf.copy(t = v)) } }
                if (bf.g.isNotEmpty()) item(key = "g") { Chip("${bf.g} ✕", true) { Ui.saveBf(bf.copy(g = "")) } }
            }
        }
        val f: (List<Title>) -> List<Title> = { l -> if (bf.count > 0) l.filter { bf.pass(it) } else l }
        if (searching) {
            val r = f(Books.results)
            when {
                Books.searching && Books.results.isEmpty() -> item { Spin() }
                Books.err.isNotEmpty() && Books.results.isEmpty() -> item { BooksErr() }
                Books.results.isEmpty() -> item { MiniEmpty(Ic.search, "Sin resultados para «${Books.q.trim()}».") }
                r.isEmpty() -> item { MiniEmpty(Ic.search, "Nada de «${Books.q.trim()}» con estos filtros.") }
                else -> { item { SubHead("${r.size} ${if (r.size == 1) "resultado" else "resultados"}${if (r.size < Books.results.size) " con estos filtros" else ""}") }; item { Grid(r, Ui::open, Act::quickAdd) } }
            }
            return@TabPage
        }
        if (bf.count == 0) Books.hero.firstOrNull()?.let { h -> item(key = "bhero") { Hero(h, "TENDENCIA DE LA SEMANA") } }
        val rd = f(Store.booksIn("playing")); val pend = f(Store.booksIn("pending")).reversed()
        if (bf.count == 0 && Books.home == null && (Books.loading || Books.err.isEmpty())) item(key = "load") { Loader(rd.isEmpty() && pend.isEmpty()) }
        if (rd.isNotEmpty()) { item { SectionTitle("Leyendo ahora") { Ui.tab = "books" } }; item { Rail(rd, Ui::open, Act::quickAdd) } }
        if (pend.isNotEmpty()) { item { SectionTitle("Quiero leer") { Ui.libList = "watchlist"; Ui.tab = "library" } }; item { Rail(pend, Ui::open, Act::quickAdd) } }
        if (bf.count > 0) {
            when {
                Books.br.isNotEmpty() -> {
                    item { SectionTitle(bf.title) }; item { Grid(Books.br, Ui::open, Act::quickAdd) }
                    if (!Books.brEnd) item { if (Books.brBusy) Spin() else Box(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp), contentAlignment = Alignment.Center) { PillBtn("Ver más") { Cloud0.launch { Books.browse(Ui.bf) } } } }
                }
                Books.brBusy || !Books.brEnd -> item { Spin() }
                Books.err.isNotEmpty() -> item { BooksErr() }
                else -> item { MiniEmpty(Ic.sliders, "Nada con estos filtros.") }
            }
            item { BooksCredit() }
            return@TabPage
        }
        val home = Books.home
        if (home == null) { if (Books.err.isNotEmpty() && !Books.loading) item { BooksErr() }; return@TabPage }
        home.forEach { r ->
            val go = Books.RAIL[r.id]
            item { if (go != null) SectionTitle(r.t) { Ui.saveBf(BFilters(go.first, go.second)) } else SectionTitle(r.t) }
            item { Rail(r.l, Ui::open, Act::quickAdd) }
        }
        item { BooksCredit() }
    }
}

@Composable
private fun BooksCredit() = Text("Datos: Open Library, AniList y MangaDex", color = C.faint, fontSize = 11.5.sp, modifier = Modifier.padding(16.dp))

@Composable
fun BooksErr() {
    Offline { Cloud0.launch { Books.err = ""; Books.loadHome(true); if (Ui.bf.count > 0) { Books.resetBrowse(); Books.browse(Ui.bf) }; if (Books.q.isNotBlank()) Books.search(Books.q) } }
}

/* ======================= LIBROS (pestaña): lo que lees, lo que quieres leer y lo leído ======================= */

@Composable
fun BooksScreen() {
    Bus.rev.intValue
    val rd = Store.booksIn("playing"); val pend = Store.booksIn("pending").reversed(); val dropped = Store.booksIn("dropped")
    val done = Store.booksIn("done").sortedByDescending { Store.watchedAt[it.key].orEmpty() }
    LaunchedEffect(Unit) { Books.loadHome() }
    TabPage {
        item { PageTitle("Libros") }
        if (rd.isEmpty() && pend.isEmpty() && done.isEmpty() && dropped.isEmpty()) item {
            EmptyState(Books.home?.firstOrNull()?.l.orEmpty(), Ic.book, "Aún no tienes libros", "Busca un libro o un manga y márcalo como «Quiero leer», «Leyendo» o «Leído». Aquí verás por dónde vas.", "Explorar libros") { Ui.tab = "home"; Ui.focusSearch++ }
        }
        if (rd.isNotEmpty()) { item { SubHead("Leyendo · ${rd.size}", "Toca + para avanzar") }; items(rd, key = { "r" + it.key }) { BookRow(it) } }
        if (pend.isNotEmpty()) { item { GHead("Quiero leer · ${pend.size}") }; items(pend, key = { "w" + it.key }) { BookRow(it) } }
        if (done.isNotEmpty()) item {
            GHead("Leídos · ${done.size}")
            Group(inset = 72.dp) { done.take(15).forEach { m ->
                ActRow(m, null, m.title, Store.watchedAt[m.key]?.let { "Leído el ${Dates.shortW(it)}" } ?: "Leído", Store.ratings[m.key]?.let { "★ $it" })
            } }
        }
        if (dropped.isNotEmpty()) item {
            GHead("Abandonados · ${dropped.size}")
            Group(inset = 72.dp) { dropped.forEach { m -> ActRow(m, null, m.title, if (Books.pg(m.key) > 0) Books.progTxt(m) else cap(m.type)) } }
        }
    }
}

/** Barra de progreso (naranja de Libros) */
@Composable
fun ProgBar(frac: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)).background(C.elev2)) {
        Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(BOOK))
    }
}

@Composable
private fun RoundBtn(ic: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).press(onClick, .82f).clip(CircleShape).background(Color(0x14FFFFFF)).border(1.dp, Color(0x24FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
        Icon(ic, label, tint = Color.White, modifier = Modifier.size(if (ic == Ic.plus) 18.dp else 16.dp))
    }
}

@Composable
private fun BookRow(m: Title) {
    Bus.rev.intValue
    val st = Store.gameState(m.key); val t = Books.total(m); val p = Books.pg(m.key)
    CardRow({ Ui.open(m.key) }) {
        Thumb(m)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(m.title, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (st == "playing") Books.progTxt(m) + (if (t > 0 && p > 0) " · ${Books.pct(m)} %" else "") else listOf(m.author.substringBefore(","), cap(m.type)).filter { it.isNotEmpty() }.joinToString(" · "),
                color = C.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            if (st == "playing" && t > 0) ProgBar(Books.pct(m) / 100f, Modifier.padding(top = 8.dp))
            else Text(m.genres.take(2).joinToString(" · "), color = C.faint, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (st == "playing") RoundBtn(Ic.plus, if (Books.unit(m) == "p") "Apuntar la página" else "Uno más") { Act.bookStep(m.key) }
        else if (st == "pending") RoundBtn(Ic.play, "Empezar a leer") { Act.gameState(m.key, "playing") }
    }
}

/* ======================= FICHA del libro ======================= */

/** Estado: Quiero leer, Leyendo, Leído (botones grandes) y los rápidos */
@Composable
fun BookActions(m: Title) {
    Bus.rev.intValue
    val k = m.key; val st = Store.gameState(k); val fav = k in Store.favorites; val r = Store.ratings[k] ?: 0; val nl = Store.inList(k)
    val on = Color(0xFFE08600)
    Row(Modifier.padding(top = 6.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StateBtn(Modifier.weight(1f), if (st == "pending") Ic.check else Ic.bookmark, "Quiero leer", st == "pending", on) { Act.gameState(k, "pending") }
        StateBtn(Modifier.weight(1f), Ic.book, "Leyendo", st == "playing", on) { Act.gameState(k, "playing") }
        StateBtn(Modifier.weight(1f), Ic.checks, if (st == "done") (Store.watchedAt[k]?.let { Dates.shortW(it) } ?: "Leído") else "Leído", st == "done", on) { Act.gameState(k, "done") }
    }
    Row(Modifier.padding(bottom = 18.dp).fillMaxWidth()) {
        QuickG(Modifier.weight(1f), Ic.heartF, "Favorito", fav, C.accent) { Act.fav(k) }
        QuickG(Modifier.weight(1f), Ic.list, if (nl == 0) "Listas" else if (nl == 1) "En 1 lista" else "En $nl listas", nl > 0) { Ui.sheet = Sheet.Pick(k) }
        QuickG(Modifier.weight(1f), Ic.star, if (r > 0) "$r de 5" else "Valorar", r > 0, Color(0xFFC79300)) { Ui.sheet = Sheet.Rate(k) }
        QuickG(Modifier.weight(1f), Ic.x, if (st == "dropped") "Abandonado" else "Abandonar", st == "dropped") { Act.gameState(k, "dropped") }
    }
}

@Composable
private fun StepBtn(label: String, enabled: Boolean, onClick: () -> Unit) {
    val sh = RoundedCornerShape(20.dp)
    Box(Modifier.height(40.dp).widthIn(min = 52.dp).then(if (enabled) Modifier.press(onClick, .88f) else Modifier).clip(sh).background(Color(0x14FFFFFF)).border(1.dp, Color(0x24FFFFFF), sh).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) Color.White else C.faint, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** Tu progreso: barra y botones para avanzar (10 páginas o un capítulo); tocar la cifra la cambia */
@Composable
fun BookProgress(m: Title) {
    Bus.rev.intValue
    if (Store.gameState(m.key) != "playing") return
    val p = Books.pg(m.key); val t = Books.total(m); val u = Books.unit(m); val step = Books.step(m); val w = Books.WORD.getValue(u).third
    Block("Tu progreso", if (t > 0 && p > 0) "${Books.pct(m)} %" else null) {
        if (t > 0) ProgBar(Books.pct(m) / 100f)
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StepBtn("−$step", p > 0) { Act.bookAdd(m.key, -1) }
            val sh = RoundedCornerShape(14.dp)
            Row(Modifier.weight(1f).height(44.dp).press({ Ui.sheet = Sheet.Pg(m.key) }, .96f).clip(sh).background(Color(0x0DFFFFFF)).border(1.dp, Color(0x1FFFFFFF), sh),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("$p", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(if (t > 0) "de $t $w" else w, color = C.dim, fontSize = 12.5.sp, modifier = Modifier.padding(start = 6.dp))
            }
            StepBtn("+$step", true) { Act.bookAdd(m.key, 1) }
        }
    }
}

@Composable
private fun LinkPill(label: String, ic: ImageVector?, onClick: () -> Unit) {
    val sh = RoundedCornerShape(11.dp)
    Row(Modifier.clip(sh).background(C.elev).border(1.dp, C.line, sh).clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ic != null) Box(Modifier.padding(end = 8.dp).size(20.dp).clip(RoundedCornerShape(6.dp)).background(BOOK), contentAlignment = Alignment.Center) { Icon(ic, null, tint = Color.White, modifier = Modifier.size(13.dp)) }
        Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Icon(Ic.chev, null, tint = C.faint, modifier = Modifier.padding(start = 4.dp).size(11.dp))
    }
}

/** Dónde leerlo (webs oficiales), ficha (autor, editorial, extensión) y enlaces a Open Library o AniList */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.BookInfo(m: Title) {
    Bus.rev.intValue
    val ctx = LocalContext.current
    val go = { u: String -> try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (e: Exception) { } }
    if (m.read.isNotEmpty()) Block("Dónde leerlo") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { m.read.forEach { r -> LinkPill(r.site, Ic.book) { go(r.url) } } }
    }
    val len = if (Books.unit(m) == "p") (if (m.pages > 0) "${String.format(java.util.Locale("es", "ES"), "%,d", m.pages)} páginas" else "")
        else listOfNotNull(m.volumes.takeIf { it > 0 }?.let { "$it ${if (it == 1) "volumen" else "volúmenes"}" }, m.chapters.takeIf { it > 0 }?.let { "$it capítulos" }).joinToString(" · ")
    val info = listOf((if (m.type == "libro") "Autor" else "Autores") to m.author, "Editorial" to m.pub, "Extensión" to len, "Publicación" to m.year).filter { it.second.isNotEmpty() }
    val lk = listOf("openlibrary" to "Open Library", "anilist" to "AniList").filter { m.links[it.first] != null }
    if (info.isNotEmpty() || lk.isNotEmpty()) Block("Ficha") {
        if (info.isNotEmpty()) Column(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x0AFFFFFF)).padding(horizontal = 14.dp, vertical = 4.dp)) {
            info.forEach { (l, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                    Text(l, color = C.faint, fontSize = 13.5.sp, modifier = Modifier.width(104.dp))
                    Text(v, color = Color.White, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        if (lk.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lk.forEach { (id, n) -> LinkPill("Ver en $n", null) { go(m.links.getValue(id)) } }
        }
    }
}

/* ======================= Hojas ======================= */

/** Filtros de Libros: tipo y género (cada tipo enseña sus géneros) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BFiltersSheet() {
    Bus.rev.intValue
    val f = Ui.bf
    H3("Filtros")
    @Composable fun grp(t: String, opts: List<Pair<String, String>>, cur: String, set: (String) -> Unit) {
        H5(t)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { opts.forEach { (v, l) -> Chip(l, v == cur) { set(v) } } }
    }
    grp("Tipo", BFilters.TYPES, f.t) { Ui.saveBf(f.copy(t = it)) }
    grp("Género", listOf("" to "Todos") + BFilters.GEN.filter { BFilters.genOk(it, f.t) }.map { it to it }, f.g) { Ui.saveBf(f.copy(g = it)) }
    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Btn("Restablecer", Modifier.weight(1f), ghost = true) { Ui.saveBf(BFilters()) }
        Btn("Listo", Modifier.weight(1f)) { Ui.sheet = null }
    }
}

/** ¿Por qué página (capítulo, volumen) vas? */
@Composable
internal fun PgSheet(k: String) {
    Bus.rev.intValue
    val m = Store.item(k) ?: return
    val u = Books.unit(m); val t = Books.total(m)
    // Lo que ya había sale seleccionado: al escribir se sustituye
    var v by remember(k) { Books.pg(k).takeIf { it > 0 }?.toString().orEmpty().let { mutableStateOf(TextFieldValue(it, TextRange(0, it.length))) } }
    val focus = remember { FocusRequester() }
    val save = { Ui.sheet = null; Act.bookPg(k, v.text.toIntOrNull() ?: 0) }
    H3(when (u) { "p" -> "¿Por qué página vas?"; "v" -> "¿Por qué volumen vas?"; else -> "¿Por qué capítulo vas?" })
    P(m.title + if (t > 0) " · $t ${Books.WORD.getValue(u).third}" else "")
    Box(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(14.dp)).background(C.sheetRow).padding(horizontal = 14.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
        if (v.text.isEmpty()) Text("0", color = C.faint, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        BasicTextField(v, { s -> val t = s.text.filter { it.isDigit() }.take(5); v = if (t == s.text) s else TextFieldValue(t, TextRange(t.length)) }, singleLine = true, cursorBrush = SolidColor(Color.White),
            textStyle = TextStyle(color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus))
    }
    Btn("Guardar", Modifier.fillMaxWidth()) { save() }
    LaunchedEffect(Unit) { delay(300); try { focus.requestFocus() } catch (e: Exception) { } }
}
