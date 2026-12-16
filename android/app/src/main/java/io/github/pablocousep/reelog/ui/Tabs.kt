package io.github.pablocousep.reelog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.*

/* ======================= SERIES: mis series + calendario ======================= */

@Composable
fun SeriesScreen() {
    Bus.rev.intValue
    val l = Store.followed()
    LaunchedEffect(Unit) { l.filter { !it.full && it.tmdb != 0 }.take(25).forEach { Tmdb.ensureFull(it) } }
    LaunchedEffect(Ui.progTab, Tmdb.mode) { if (Ui.progTab == "b" && Tmdb.mode == "live" && Tmdb.tvUpcoming == null) Tmdb.loadTvUpcoming() }
    TabPage {
        item { PageTitle("Series") }
        item { Segmented(listOf("a" to "Mis series", "b" to "Calendario"), Ui.progTab, { Ui.progTab = it }) }
        if (Ui.progTab == "a") {
            if (l.isEmpty()) item { EmptyState(Tmdb.series, Ic.tv, "Aún no sigues ninguna serie", "Guarda una en pendientes o marca un episodio y aquí verás tu progreso y el siguiente capítulo.", "Explorar series") { Ui.tab = "home"; Explore.f = Filters(type = "tv") } }
            else {
                val s = l.sortedByDescending { if (Store.nextEp(it) != null) 1 else 0 }
                item { SubHead("${s.size} ${if (s.size == 1) "serie" else "series"}", "Toca ✓ para marcar el siguiente") }
                items(s, key = { it.key }) { SeriesRow(it, Ui::open, Act::markNext) }
            }
        } else item {
            val today = Dates.today()
            val mine = l.mapNotNull { m -> m.nextAir?.takeIf { it.date >= today }?.let { Triple(it.date, m, "T${it.s} · E${it.e}" + if (it.name.isNotEmpty() && !Store.spoil) " — ${it.name}" else "") } }.sortedBy { it.first }
            val seen = mine.map { it.second.key }.toSet()
            CalBlock("De lo que sigues", mine, "No hay episodios próximos de tus series.", Ui::open)
            if (Tmdb.mode == "live" && Tmdb.tvUpcoming == null) { GHead("Próximos estrenos de series"); Spin() }
            else CalBlock("Próximos estrenos de series", (Tmdb.tvUpcoming ?: emptyList()).filter { it.premiere >= today && it.key !in seen }.sortedBy { it.premiere }.take(20).map { Triple(it.premiere, it, "Estreno de la serie") }, "Sin estrenos próximos.", Ui::open)
        }
    }
}

/* ======================= PELÍCULAS: mis películas + calendario ======================= */

@Composable
fun MoviesScreen() {
    Bus.rev.intValue
    val today = Dates.today()
    val p = Store.watchlist.mapNotNull { Store.item(it) }.filter { it.type == "película" }
    val recent = Store.watched.mapNotNull { Store.item(it) }.filter { it.type == "película" }.sortedByDescending { Store.watchedAt[it.key].orEmpty() }.take(15)
    LaunchedEffect(Unit) { (p + recent).filter { !it.full && it.tmdb != 0 }.take(25).forEach { Tmdb.ensureFull(it) } }
    TabPage {
        item { PageTitle("Películas") }
        item { Segmented(listOf("a" to "Mis películas", "b" to "Calendario"), Ui.movTab, { Ui.movTab = it }) }
        if (Ui.movTab == "a") {
            val avail = p.filter { !(it.date.isNotEmpty() && it.date > today) }
            val soon = p.filter { it.date.isNotEmpty() && it.date > today }.sortedBy { it.date }
            if (p.isEmpty() && recent.isEmpty()) item { EmptyState(Tmdb.movies, Ic.clap, "Tu cartelera está vacía", "Guarda películas con «+» y aquí tendrás tus pendientes, las que ya has visto y cuándo se estrena cada una.", "Explorar películas") { Ui.tab = "home"; Explore.f = Filters(type = "movie") } }
            if (avail.isNotEmpty()) { item { SubHead("Pendientes · ${avail.size}", "Toca ✓ cuando la veas") }; items(avail, key = { "a" + it.key }) { MovieRow(it) } }
            if (soon.isNotEmpty()) { item { GHead("Aún sin estrenar") }; items(soon, key = { "s" + it.key }) { MovieRow(it) } }
            if (recent.isNotEmpty()) item {
                GHead("Vistas hace poco")
                Group(inset = 72.dp) { recent.forEach { m ->
                    ActRow(m, null, m.title, Store.watchedAt[m.key]?.let { "Vista el ${Dates.shortW(it)}" } ?: "Vista", Store.ratings[m.key]?.let { "★ $it" })
                } }
            }
        } else item {
            val mine = p.filter { it.date.isNotEmpty() && it.date >= today }.sortedBy { it.date }.map { Triple(it.date, it, "Estreno en cines") }
            val seen = mine.map { it.second.key }.toSet()
            CalBlock("De tus pendientes", mine, "Ninguna de tus pendientes tiene estreno próximo.", Ui::open)
            CalBlock("Próximos estrenos de cine", Tmdb.upcoming.filter { it.date.isNotEmpty() && it.date >= today && it.key !in seen }.sortedBy { it.date }.take(20).map { Triple(it.date, it, "Estreno en cines") }, "Sin estrenos próximos.", Ui::open)
        }
    }
}

@Composable
private fun MovieRow(m: Title) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val today = Dates.today(); val fut = m.date.isNotEmpty() && m.date > today
    CardRow({ Ui.open(m.key) }) {
        Thumb(m)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(m.title, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (fut) "Estreno el ${Dates.short(m.date)}" else listOf(m.year, m.runtime).filter { it.isNotEmpty() }.joinToString(" · "), color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            Text(if (fut) Dates.inDays(m.date) else m.genres.take(2).joinToString(" · "), color = C.faint, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (!fut) CheckCircle { Act.watched(m.key) }
    }
}

/** Fila de actividad: carátula pequeña (con icono), título, texto y a la derecha hora/insignia */
@Composable
fun ActRow(m: Title, badgeIcon: ImageVector?, title: String, sub: String, right: String? = null, badgeColor: Color = Color.White, lead: (@Composable () -> Unit)? = null) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // .act: padding 12px 18px, separación 14, carátula de 40 (radio 7), título 15/700, texto 12px #8e8e93, nota 12/700 amarilla
    Row(Modifier.fillMaxWidth().clickable { Ui.open(m.key) }.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        lead?.invoke()
        Box {
            Box(Modifier.width(40.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(7.dp))) { Placeholder(m, 14.dp); Img(m.poster, Modifier.fillMaxSize()) }
            if (badgeIcon != null) Box(Modifier.align(Alignment.BottomEnd).offset(6.dp, 6.dp).size(22.dp).clip(CircleShape).background(Color(0xFF1C1C1E)).border(2.dp, Color.Black, CircleShape), contentAlignment = Alignment.Center) {
                Icon(badgeIcon, null, tint = badgeColor, modifier = Modifier.size(12.dp))
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, color = Color(0xFF8E8E93), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
        if (right != null) Text(right, color = if (right.startsWith("★")) C.star else C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

/* ======================= ACTIVIDAD: novedades + tu actividad ======================= */

// --k de la web (.k-ep, .k-today…)
private val KIND_COLOR = mapOf("ep" to Color(0xFFFF453A), "today" to Color(0xFFFF9F0A), "soon" to Color(0xFF0A84FF), "season" to Color(0xFFBF5AF2), "saga" to Color(0xFF64D2FF), "avail" to Color(0xFF30D158), "off" to Color(0xFF8E8E93), "info" to Color(0xFF8E8E93))
private fun kindIcon(k: String) = when (k) { "saga" -> Ic.folder; "avail", "today" -> Ic.play; "ep" -> Ic.tv; "soon" -> Ic.cal; "season" -> Ic.spark; "off" -> Ic.x; else -> Ic.bell }

@Composable
fun ActivityScreen() {
    Bus.rev.intValue
    val u = News.unread()
    LaunchedEffect(Ui.actTab, u) { if (Ui.actTab == "news" && u > 0) News.markRead() }
    TabPage {
        item { PageTitle("Actividad") }
        item { SecChips(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) }
        val su = io.github.pablocousep.reelog.data.Social.unread()
        val g = Ui.sec == Sec.GAMES
        val tab = if (g && Ui.actTab == "news") "mine" else Ui.actTab   // las novedades son de cine y series
        item { Segmented(if (g) listOf("mine" to "Tu actividad", "friends" to ("Amigos" + if (su > 0) " · $su" else ""))
            else listOf("news" to ("Novedades" + if (u > 0) " · $u" else ""), "friends" to ("Amigos" + if (su > 0) " · $su" else ""), "mine" to "Tu actividad"), tab, { Ui.actTab = it }) }
        when (tab) { "news" -> item { NewsBody() }; "friends" -> item { Column { FriendsBody() } }; else -> item { MineBody() } }
    }
}

@Composable
private fun NewsBody() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val today = Dates.today()
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("De lo que sigues", color = C.dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        PillBtn("Buscar ahora", Ic.search) { Cloud0.launch { Ui.show("Buscando novedades…"); val c = News.check(true); Ui.show(if (c > 0) "$c novedad${if (c > 1) "es" else ""} de lo que sigues" else "Sin novedades") } }
    }
    if (News.items.isEmpty()) {
        val fl = Store.followed()
        EmptyState(if (fl.size > 2) fl else Tmdb.series, Ic.bell, "Sin novedades por ahora", "Te avisaremos aquí de nuevos episodios, temporadas, estrenos y secuelas de lo que sigues.", if (fl.isEmpty()) "Seguir una serie" else null) { Ui.tab = "home"; Explore.f = Filters(type = "tv") }
        return
    }
    val txt = { x: NewsItem -> if (Store.spoil) x.text.replace(Regex(" «[^»]*»"), "") else x.text }
    val f = News.items.find { News.isNew(it) && Store.item(it.k)?.backdrop != null }
    if (f != null) {
        val m = Store.item(f.k)!!; val (kc, kl) = News.kind(f)
        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp).fillMaxWidth().aspectRatio(16f / 9f).press({ Ui.open(f.k) }, .98f).clip(RoundedCornerShape(24.dp)).background(grad(f.k))) {
            Img(m.backdrop, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color(0x0D000000), 1f to Color(0xE0000000))))
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 18.dp, vertical = 16.dp)) {
                KindTag(kc, kl, solid = true)
                Text(hl(txt(f), m.title), color = Color(0xFFE5E5EA), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.7.sp, letterSpacing = (-.2).sp, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                Text(Dates.ago(f.t), color = Color(0xFFC7C7CC), fontSize = 12.5.sp)
            }
        }
    }
    val rest = News.items.filter { it !== f }; val used = mutableSetOf<NewsItem>()
    listOf<Pair<String, (NewsItem) -> Boolean>>("Hoy" to { x -> Dates.isoOf(x.t) == today }, "Esta semana" to { x -> System.currentTimeMillis() - x.t < 7 * 864e5 }, "Antes" to { _ -> true }).forEach { (t, fn) ->
        val l = rest.filter { it !in used && fn(it) }; used.addAll(l)
        if (l.isNotEmpty()) {
            GHead(t)
            // .nwlist: cada novedad es una tarjeta (.nw), las no leídas con tinte rojo y punto
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { l.forEach { x ->
                val m = Store.item(x.k); val (kc, kl) = News.kind(x); val fut = x.whenD.isNotEmpty() && x.whenD >= today; val nu = News.isNew(x)
                val sh = RoundedCornerShape(22.dp)
                Box(Modifier.fillMaxWidth().then(if (m != null) Modifier.press({ Ui.open(x.k) }, .98f) else Modifier).clip(sh)
                    .background(if (nu) Brush.horizontalGradient(0f to Color(0x1AFF453A), .55f to Color(0x0EFFFFFF)) else Brush.linearGradient(listOf(Color(0x0EFFFFFF), Color(0x0EFFFFFF))))
                    .border(1.dp, if (nu) Color(0x59FF453A) else Color(0x1AFFFFFF), sh).topLight(.09f, sh)) {
                    Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(56.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp))) { Placeholder(m, 18.dp); if (m != null) Img(m.poster, Modifier.fillMaxSize()) }
                        Column(Modifier.weight(1f).padding(start = 13.dp)) {
                            KindTag(kc, kl)
                            Text(hl(txt(x), m?.title), color = Color(0xFFC7C7CC), fontSize = 14.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (fut) Row(Modifier.padding(end = 10.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x1AFFFFFF)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Ic.cal, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    Text(if (x.whenD == today) "Hoy" else cap(Dates.shortW(x.whenD)), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 5.dp))
                                }
                                Text(Dates.ago(x.t), color = C.faint, fontSize = 12.sp)
                            }
                        }
                    }
                    if (nu) Box(Modifier.align(Alignment.TopEnd).padding(12.dp).size(8.dp).clip(CircleShape).background(C.accent))
                }
            } }
        }
    }
}

@Composable
private fun KindTag(kc: String, kl: String, solid: Boolean = false) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val col = KIND_COLOR[kc] ?: Color.White
    val fg = if (!solid) col else if (kc in setOf("ep", "soon", "season")) Color.White else Color.Black
    Row(Modifier.then(if (solid) Modifier.clip(RoundedCornerShape(12.dp)).background(col).padding(horizontal = 10.dp, vertical = 5.dp) else Modifier), verticalAlignment = Alignment.CenterVertically) {
        Icon(kindIcon(kc), null, tint = fg, modifier = Modifier.size(13.dp))
        Text(kl.uppercase(), color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp, modifier = Modifier.padding(start = 5.dp))
    }
}

/** El título en blanco y negrita dentro de la frase */
private fun hl(text: String, title: String?) = buildAnnotatedString {
    val i = if (title.isNullOrEmpty()) -1 else text.indexOf(title)
    if (i < 0) append(text) else {
        append(text.substring(0, i)); withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(title!!) }; append(text.substring(i + title!!.length))
    }
}

private val VERB = mapOf("ep" to Triple("Viste", Ic.tv, Color(0xFF30D158)), "watched" to Triple("Vista", Ic.checks, Color(0xFF0A84FF)), "rated" to Triple("Puntuada", Ic.star, C.star),
    "fav" to Triple("Favorita", Ic.heartF, C.accent), "added" to Triple("Añadida a pendientes", Ic.bookmark, Color(0xFFBF5AF2)), "list" to Triple("Añadida a una lista", Ic.list, Color(0xFF64D2FF)))

private val VERB_G = mapOf("watched" to Triple("Terminado", Ic.trophy, Color(0xFF30D158)), "playing" to Triple("Empezaste a jugar", Ic.pad, Color(0xFF0A84FF)),
    "dropped" to Triple("Abandonado", Ic.x, Color(0xFF8E8E93)), "rated" to Triple("Valorado", Ic.star, C.star), "fav" to Triple("Favorito", Ic.heartF, C.accent),
    "added" to Triple("Añadido a pendientes", Ic.bookmark, Color(0xFFBF5AF2)))

@Composable
private fun MineBody() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val g = Ui.sec == Sec.GAMES
    val acts = Store.activity.filter { Store.item(it.k) != null && Sec.of(it.k) == Ui.sec }
    if (acts.isEmpty()) { if (g) EmptyState(Games.popular, Ic.pad, "Tu historial empieza aquí", "Cada juego que empieces, termines o valores quedará guardado aquí, día a día.", "Descubrir juegos") { Ui.tab = "home" }
        else EmptyState(Tmdb.trending, Ic.checks, "Tu historial empieza aquí", "Cada película que veas, cada episodio y cada nota quedará guardado aquí, día a día.", "Descubrir títulos") { Ui.tab = "home" }; return }
    val wk = acts.filter { System.currentTimeMillis() - it.t < 7 * 864e5 }; val c = { v: String -> wk.count { it.verb == v } }
    GHead("Últimos 7 días")
    Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (if (g) listOf(Triple(c("playing"), "empezados", "playing"), Triple(c("watched"), if (c("watched") == 1) "terminado" else "terminados", "watched"),
            Triple(c("rated"), if (c("rated") == 1) "valorado" else "valorados", "rated"), Triple(c("added") + c("fav") + c("list"), "guardados", "added"))
        else listOf(Triple(c("ep"), if (c("ep") == 1) "episodio" else "episodios", "ep"), Triple(c("watched"), if (c("watched") == 1) "vista" else "vistas", "watched"),
            Triple(c("rated"), if (c("rated") == 1) "valorada" else "valoradas", "rated"), Triple(c("added") + c("fav") + c("list"), "guardadas", "added"))).forEach { (n, l, v) ->
            val (_, ic, col) = (if (g) VERB_G[v] else null) ?: VERB[v]!!
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color(0x0EFFFFFF)).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(ic, null, tint = col, modifier = Modifier.size(16.dp))
                Text("$n", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(l, color = C.faint, fontSize = 11.sp)
            }
        }
    }
    acts.groupBy { Dates.dayLabel(it.t) }.forEach { (day, l) ->
        GHead(day)
        Group(inset = 72.dp) { l.forEach { a ->
            val m = Store.item(a.k)!!; val (vl, ic, col) = (if (m.isGame && a.verb == "watched" && Store.gameEnd(m)) Triple("Jugado", Ic.checks, Color(0xFF30D158)) else null)
                ?: (if (m.isGame) VERB_G[a.verb] else null) ?: VERB[a.verb] ?: Triple("Actualizada", Ic.list, Color.White)
            val what = when { a.verb == "ep" -> "Viste ${a.x}"; a.verb == "list" -> (if (m.isGame) "Añadido a «${a.x}»" else "Añadida a «${a.x}»"); a.verb == "rated" && Store.ratings[a.k] != null -> (if (m.isGame) "Valorado " else "Puntuada ") + "★".repeat(Store.ratings[a.k]!!); else -> vl }
            ActRow(m, ic, m.title, what, if (System.currentTimeMillis() - a.t < 864e5) Dates.ago(a.t) else Dates.hhmm(a.t), col)
        } }
    }
}

/* ======================= BIBLIOTECA ======================= */

@Composable
fun LibraryScreen() {
    Bus.rev.intValue
    val ll = Ui.libList
    if (ll != null) { if (ll == "diary") DiaryScreen() else ListScreen(ll); return }
    val sec = Ui.sec; val g = sec == Sec.GAMES
    val ins = { l: Collection<String> -> l.count { Sec.of(it) == sec } }
    val lists = Store.lists.filter { Store.listSec(it) == sec }
    TabPage {
        item { PageTitle("Biblioteca") }
        item { SecChips(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) }
        item {
            if (g) Group {
                Row0(Ic.pad, "Jugando", count = "${Store.gamesIn("playing").size}") { Ui.libList = "playing" }
                Row0(Ic.trophy, "Terminados", count = "${ins(Store.watched)}") { Ui.libList = "watched" }
                Row0(Ic.bookmark, "Pendientes de jugar", count = "${ins(Store.watchlist)}") { Ui.libList = "watchlist" }
                Row0(Ic.x, "Abandonados", count = "${Store.gamesIn("dropped").size}") { Ui.libList = "dropped" }
            } else Group {
                Row0(Ic.checks, "Visto", count = "${ins(Store.watched)}") { Ui.libList = "watched" }
                Row0(Ic.bookmark, "Pendiente de ver", count = "${ins(Store.watchlist)}") { Ui.libList = "watchlist" }
            }
            Group {
                Row0(Ic.heartF, "Favoritos", count = "${ins(Store.favorites)}") { Ui.libList = "favorites" }
                Row0(Ic.star, "Valoraciones", count = "${ins(Store.ratings.keys)}") { Ui.libList = "ratings" }
            }
            if (!g) Group { Row0(Ic.book, "Diario", count = "${Store.diary.count { Sec.of(it.k) == sec }}") { Ui.libList = "diary" } }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Mis listas", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.3).sp, modifier = Modifier.weight(1f))
                IconBtn(Ic.plus, { Ui.sheet = Sheet.NewList(null) }, size = 38.dp)
            }
            if (lists.isEmpty()) Column(Modifier.fillMaxWidth().padding(start = 30.dp, end = 30.dp, top = 26.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (g) "Crea una lista para agrupar tus juegos." else "Crea una lista para agrupar tus películas y series.", color = C.dim, fontSize = 15.sp, lineHeight = 22.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Box(Modifier.padding(top = 16.dp)) { PillBtn("Nueva lista", big = true) { Ui.sheet = Sheet.NewList(null) } }
            } else Group { lists.forEach { L ->
                val cov = (L.cover?.let { Store.item(it) } ?: L.items.mapNotNull { Store.item(it) }.lastOrNull { it.poster != null })
                Row0(null, L.name, count = "${L.items.size}", lead = {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(Color(0x14FFFFFF)), contentAlignment = Alignment.Center) {
                        if (cov?.poster != null) Img(cov.poster, Modifier.fillMaxSize()) else Icon(Ic.list, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }) { Ui.lmode = "grid"; Ui.tierSel = null; Ui.libList = "u:" + L.id }
            } }
        }
    }
}

@Composable
private fun ListScreen(which: String) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val U = if (which.startsWith("u:")) Store.lists.find { it.id == which.drop(2) } else null
    if (which.startsWith("u:") && U == null) { LaunchedEffect(Unit) { Ui.libList = null }; return }
    val g = Ui.sec == Sec.GAMES
    val (title, all, msg) = when (which) {
        "watched" -> Triple(if (g) "Terminados" else "Visto", Store.watched, if (g) "Aún no has terminado ningún juego." else "Aún no has marcado nada como visto.")
        "watchlist" -> Triple(if (g) "Pendientes de jugar" else "Pendiente de ver", Store.watchlist, "No tienes nada pendiente. Pulsa «+» en cualquier título para guardarlo aquí.")
        "playing" -> Triple("Jugando", Store.gamesIn("playing").map { it.key }, "No estás jugando a nada ahora mismo.")
        "dropped" -> Triple("Abandonados", Store.gamesIn("dropped").map { it.key }, "No has abandonado ningún juego.")
        "favorites" -> Triple("Favoritos", Store.favorites, "Aún no tienes favoritos.")
        "ratings" -> Triple("Valoraciones", Store.ratings.keys.toList(), "Aún no has puntuado nada.")
        else -> Triple(U!!.name, U.items, "Esta lista está vacía. Añade títulos desde su ficha con «Listas».")
    }
    val keys = if (U != null) all else all.filter { Sec.of(it) == Ui.sec }
    var items = keys.mapNotNull { Store.item(it) }.let { if (U?.manual == true) it else it.reversed() }
    var emptyMsg = msg
    val showWl = which == "watchlist" && (if (g) Store.myGPlat.isNotEmpty() else Store.myProv.isNotEmpty()) && items.isNotEmpty()
    val onMineW: (Title) -> Boolean = { if (g) GPlat.playable(it) else Platforms.onMine(it.key) != null }
    LaunchedEffect(showWl) { if (showWl && !g) Platforms.refresh() }
    if (showWl && Ui.wlFilter == "mine") { items = items.filter(onMineW); emptyMsg = if (g) "Ninguno de tus pendientes se puede jugar en tus plataformas." else "Nada de tus pendientes está ahora en tus plataformas." }
    TabPage(top = {
        TopRow {
            IconBtn(Ic.back, { Ui.libList = null })
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(horizontal = 2.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (U != null) IconBtn(Ic.dots, { Ui.sheet = Sheet.EditList(U.id) })
        }
    }) {
        if (showWl) item { Segmented(listOf("all" to "Todo", "mine" to "En mis plataformas · ${keys.mapNotNull { Store.item(it) }.count(onMineW)}"), Ui.wlFilter, { Ui.wlFilter = it }) }
        val mode = if (U != null && items.isNotEmpty()) Ui.lmode else "grid"
        if (U != null && items.isNotEmpty()) item { Segmented(listOf("grid" to "Cuadrícula", "sort" to "Ordenar", "tier" to "Tier list"), Ui.lmode, { Ui.lmode = it; Ui.tierSel = null }) }
        item {
            val n = "${items.size} ${if (g) (if (items.size == 1) "juego" else "juegos") else if (items.size == 1) "título" else "títulos"}"
            when {
                mode == "sort" && items.size > 1 -> SubHead(n, "Arrastra ⠿ para ordenar")
                mode == "tier" -> { val scope = rememberCoroutineScope(); val ctx = androidx.compose.ui.platform.LocalContext.current
                    SubHead(n, "Exportar imagen") { exportTier(scope, ctx, U!!, items) } }
                else -> SubHead(n)
            }
        }
        if (items.isEmpty()) item { EmptyState(if (g) Games.popular else Tmdb.trending, if (g) Ic.pad else Ic.bookmark, "Nada por aquí todavía", emptyMsg) }
        else when (mode) {
            "sort" -> item { SortList(U!!, items) }
            "tier" -> item { TierBoard(U!!, items) }
            else -> item { Grid(items, Ui::open, Act::quickAdd) }
        }
    }
}

@Composable
private fun DiaryScreen() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val l = Store.diary.filter { Store.item(it.k) != null && Sec.of(it.k) == Ui.sec }.sortedByDescending { it.d }
    val seen = mutableSetOf<String>(); val re = mutableSetOf<String>()
    l.reversed().forEach { if (it.k in seen) re.add(it.id); seen.add(it.k) }
    TabPage(top = {
        TopRow {
            IconBtn(Ic.back, { Ui.libList = null })
            Text("Diario", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 2.dp))
        }
    }) {
        item { SubHead("${l.size} visionado${if (l.size == 1) "" else "s"}" + if (re.isNotEmpty()) " · ${re.size} re-visionado${if (re.size == 1) "" else "s"}" else "") }
        if (l.isEmpty()) item { EmptyState(emptyList(), Ic.book, "Tu diario está vacío", "Cuando marques algo como visto aparecerá aquí, y podrás apuntar cada vez que lo vuelvas a ver.") }
        l.groupBy { Dates.stampDay(it.d)?.take(7).orEmpty() }.forEach { (ym, g) ->
            item(key = "m$ym") {
                GHead(Dates.monthLabel(ym))
                Group(inset = 72.dp) { g.forEach { x ->
                    val m = Store.item(x.k)!!; val d = Dates.stampDay(x.d)
                    val sub = listOfNotNull(if (x.r > 0) "★".repeat(x.r) else null, if (x.id in re) "Re-visionado" else null, x.note.ifEmpty { if (m.isSerie) "Serie completa" else null }).joinToString("  ")
                    ActRow(m, null, m.title, sub, lead = { Text(d?.takeLast(2)?.toInt()?.toString() ?: "–", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp)) })
                } }
            }
        }
    }
}
