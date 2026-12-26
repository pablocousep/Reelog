package io.github.pablocousep.reelog.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.sp
import io.github.pablocousep.reelog.data.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(k: String) {
    Bus.rev.intValue
    val m = Store.item(k) ?: return
    val scroll = rememberScrollState()
    val ctx = LocalContext.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(k) { focus.clearFocus() }   // al llegar desde la búsqueda, el teclado se quita
    Box(Modifier.fillMaxSize().background(C.bg)) {
        val src = Modifier.glassSource(1f)
        NoGlass {
        Column(src.fillMaxSize().background(C.bg).verticalScroll(scroll).padding(bottom = 120.dp)) {
            // Fondo con parallax. Con su tráiler en marcha, el vídeo ES el banner: ocupa todo el ancho justo
            // bajo la barra de estado (sin la imagen) y el título queda debajo
            val here = Ui.trailer != null && Ui.trailerKey == k
            val topIn = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            LaunchedEffect(Ui.trailerTop) { if (here) scroll.animateScrollTo(0) }
            BoxWithConstraints(Modifier.fillMaxWidth().then(if (here) Modifier.height(topIn + (LocalConfiguration.current.screenWidthDp.dp * 9f / 16f) + 92.dp) else Modifier.aspectRatio(16f / 13f)).clipToBounds()) {
                if (!here) {
                    Box(Modifier.fillMaxSize().graphicsLayer { translationY = scroll.value * .35f; val s = 1f + scroll.value / 1400f; scaleX = s; scaleY = s }.background(grad(k))) {
                        Img(m.backdrop ?: m.poster, Modifier.fillMaxSize())
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x33000000), .55f to Color(0x80000000), 1f to Color.Black)))
                } else {
                    Box(Modifier.fillMaxWidth().height(topIn + LocalConfiguration.current.screenWidthDp.dp * 9f / 16f).background(Color.Black).onGloballyPositioned { c ->
                        if (Ui.detail.lastOrNull() == k) Ui.trailerDock = androidx.compose.ui.geometry.Rect(c.positionInRoot(), c.size.toSize())
                    })
                    DisposableEffect(Unit) { onDispose { Ui.trailerDock = null } }
                }
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                    Text(m.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 30.sp, letterSpacing = (-.5).sp)
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        if ((m.isGame || m.isBook) && m.rating > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Ic.star, null, tint = C.star, modifier = Modifier.size(14.dp))
                            Text(String.format(java.util.Locale.US, "%.1f", m.rating), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                        }
                        val r = if (m.isGame || m.isBook) null else Imdb.of(k)
                        if (r != null || (!m.isGame && !m.isBook && Imdb.waiting(k))) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("IMDb", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = (-.2).sp, modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(C.star).padding(horizontal = 4.dp, vertical = 1.dp))
                            Text(r ?: "…", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 5.dp))
                        }
                        listOf(m.year, if (m.isGame) "Videojuego" else cap(m.type), m.runtime, m.dev.substringBefore(","), m.author.substringBefore(",")).filter { it.isNotEmpty() }.forEach { Text(it, color = C.dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (m.isGame) GameActions(m) else if (m.isBook) BookActions(m) else Actions(m)
                // Géneros y estreno (.meta-row)
                FlowRow(Modifier.padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (m.isGame && Store.gameEnd(m)) Tag("Sin final")
                    if (m.isBook && m.status.isNotEmpty()) Tag(m.status)
                    m.genres.forEach { Tag(it) }
                    if (m.type == "película" && m.date.isNotEmpty() && m.date > Dates.today()) Tag("Estreno: ${Dates.short(m.date)}")
                    if (m.isGame && m.date.isNotEmpty() && m.date > Dates.today()) Tag("Sale el ${Dates.short(m.date)}")
                }
                if (m.isBook) BookProgress(m)
                // .trailer: botón blanco a todo el ancho
                if (m.trailer != null) Row(Modifier.padding(bottom = 14.dp).fillMaxWidth().press({
                    if (here) Ui.stopTrailer() else m.trailer?.let { Ui.playTrailer(it, k) }   // se reproduce en el banner
                }, .96f).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(if (here) Ic.x else Ic.play, null, tint = Color.Black, modifier = Modifier.size(16.dp)); Text(if (here) "Cerrar tráiler" else "Ver tráiler", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, modifier = Modifier.padding(start = 8.dp))
                }
                if ((m.isGame && !m.full && m.overview.isEmpty() && io.github.pablocousep.reelog.data.Games.err.isEmpty()) ||
                    (m.isBook && !m.full && m.overview.isEmpty() && io.github.pablocousep.reelog.data.Books.err.isEmpty())) Block("Sinopsis") { Spin() }
                else Block("Sinopsis") {
                    Text(m.overview.ifEmpty { "Sin sinopsis disponible." }, color = Color(0xFFC7C7CC), fontSize = 14.5.sp, lineHeight = 23.2.sp)
                    if (m.ovUrl.isNotEmpty()) {   // el texto de Wikipedia se cita (CC BY-SA)
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        Text("Fuente: Wikipedia", color = C.faint, fontSize = 12.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                            modifier = Modifier.padding(top = 8.dp).clickable { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(m.ovUrl))) } catch (e: Exception) { } })
                    }
                    else if (m.isBook && m.ovSrc == "mangadex") Text("Sinopsis: MangaDex", color = C.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    else if (m.isBook && m.ovSrc == "deepl") Text("Traducción automática", color = C.faint, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                }
                if (m.isGame) GameInfo(m)
                else if (m.isBook) BookInfo(m)
                else { Providers(m); DiaryBlock(m); FriendsBlock(m) }
                // .crewb: píldora con el cargo en gris y el nombre en negrita
                if (m.crew.isNotEmpty()) FlowRow(Modifier.padding(top = 6.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    m.crew.forEach { c ->
                        Row(Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x0FFFFFFF)).clickable(enabled = c.id != 0) { Ui.sheet = Sheet.Person(c.id) }.padding(start = 14.dp, end = 12.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(c.job, color = Color(0xFF8E8E93), fontSize = 12.sp)
                            Text(c.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                            if (c.id != 0) Icon(Ic.chev, null, tint = Color(0xFF8E8E93), modifier = Modifier.padding(start = 4.dp).size(14.dp))
                        }
                    }
                }
                if (m.isSerie && !m.seasons.isNullOrEmpty()) Episodes(m)
                else if (m.isSerie && m.tmdb != 0 && Tmdb.mode == "live" && !m.full) Block("Episodios") { Spin() }
            }
            if (m.cast.isNotEmpty()) {
                H4("Reparto", Modifier.padding(start = 16.dp, top = 6.dp))
                LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    items(m.cast) { c ->
                        // .person: cara de 68, nombre 11.5/600 en dos líneas, papel 10.5 gris
                        Column(Modifier.width(76.dp).then(if (c.id != 0) Modifier.press({ Ui.sheet = Sheet.Person(c.id) }, .95f) else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(68.dp).clip(CircleShape).background(C.elev2), contentAlignment = Alignment.Center) {
                                Text(c.name.take(1), color = C.dim, fontSize = 18.sp, fontWeight = FontWeight.Bold); Img(c.photo, Modifier.fillMaxSize())
                            }
                            Text(c.name, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.4.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 7.dp))
                            Text(c.role, color = C.faint, fontSize = 10.5.sp, lineHeight = 13.1.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
            if (m.isGame) GameShots(m)
            val sim = m.similar.mapNotNull { Store.item(it) }
            if (sim.isNotEmpty()) {
                H4(if (m.isGame) "Juegos similares" else if (m.isBook) m.simT.ifEmpty { "Similares" } else if (m.isSerie) "Series similares" else "Películas similares", Modifier.padding(start = 16.dp, top = 6.dp))
                Rail(sim, Ui::open, Act::quickAdd)
            }
        }
        }
        // Botón de cerrar
        Box(Modifier.statusBarsPadding().padding(14.dp).size(38.dp).press({ Ui.closeDetail() }, .88f).glass(CircleShape, tint = Color(0x801E1E22), blur = 14.dp, sat = 1.6f, hi = 0f), contentAlignment = Alignment.Center) {
            Icon(Ic.down, null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun Tag(t: String) = Text(t, color = C.dim, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(C.elev).border(1.dp, C.line, RoundedCornerShape(9.dp)).padding(horizontal = 11.dp, vertical = 6.dp))

/** h4 de la ficha: 12px/700, mayúsculas, gris tenue */
@Composable
internal fun H4(t: String, modifier: Modifier = Modifier) = Text(t.uppercase(), color = C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .9.sp, modifier = modifier.padding(bottom = 8.dp))

/** .dblock: padding 6px 0 14px, h4 y contenido (con texto a la derecha como .ephead) */
@Composable
internal fun Block(t: String, right: String? = null, content: @Composable ColumnScope.() -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Column(Modifier.padding(top = 6.dp, bottom = 14.dp)) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t.uppercase(), color = C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .9.sp, modifier = Modifier.weight(1f))
            if (right != null) Text(right, color = C.dim, fontSize = 12.5.sp)
        }
        content()
    }
}

/** Botones principales y rápidos (primacts + quickacts) */
@Composable
private fun Actions(m: Title) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val k = m.key
    val wl = k in Store.watchlist; val wd = k in Store.watched; val fav = k in Store.favorites; val r = Store.ratings[k] ?: 0; val nl = Store.inList(k)
    Row(Modifier.padding(top = 6.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Primary(Modifier.weight(1f), if (wl) Ic.check else Ic.bookmark, if (wl) "En pendientes" else "Pendiente", wl) { Act.pending(k) }
        Primary(Modifier.weight(1f), Ic.checks, if (wd) (Store.watchedAt[k]?.let { "Vista · ${Dates.shortW(it)}" } ?: "Vista") else "Marcar vista", wd) { Act.watched(k) }
    }
    Row(Modifier.padding(bottom = 18.dp).fillMaxWidth()) {
        Quick(Modifier.weight(1f), Ic.heartF, "Favorito", fav, C.accent) { Act.fav(k) }
        Quick(Modifier.weight(1f), Ic.list, if (nl == 0) "Listas" else if (nl == 1) "En 1 lista" else "En $nl listas", nl > 0) { Ui.sheet = Sheet.Pick(k) }
        Quick(Modifier.weight(1f), Ic.star, if (r > 0) "$r de 5" else "Valorar", r > 0, Color(0xFFC79300)) { Ui.sheet = Sheet.Rate(k) }
        val on = Checkin.cur?.k == k
        if (on || !(m.isSerie && m.seasons != null && Store.nextEp(m) == null))
            Quick(Modifier.weight(1f), if (on) Ic.pause else Ic.play, if (on) "Viéndola" else "Viendo ahora", on) { Act.startCheckin(k) }
    }
}

@Composable
private fun Primary(mod: Modifier, ic: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val sh = RoundedCornerShape(27.dp)
    val bg by animateColorAsState(if (on) Color.White else Color(0x14FFFFFF), tween(300), label = "pa")
    val fg by animateColorAsState(if (on) Color.Black else Color.White, tween(300), label = "paf")
    Row(mod.height(54.dp).press(onClick, .95f).clip(sh).background(bg).border(1.dp, if (on) Color.White else Color(0x24FFFFFF), sh).topLight(if (on) 0f else .16f, sh).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(ic, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(label, color = fg, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 9.dp))
    }
}

@Composable
private fun Quick(mod: Modifier, ic: ImageVector, label: String, on: Boolean, col: Color = Color.White, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // .qa: círculo de 58 (blanco si está activo, con el icono de color en favorito y valorar), texto 12.5/600 #c7c7cc
    Column(mod.press(onClick, .88f), horizontalAlignment = Alignment.CenterHorizontally) {
        val bg by animateColorAsState(if (on) Color.White else Color(0x14FFFFFF), tween(300), label = "qa")
        Box(Modifier.size(58.dp).clip(CircleShape).background(bg).border(1.dp, if (on) Color.White else Color(0x21FFFFFF), CircleShape).topLight(if (on) 0f else .16f, CircleShape), contentAlignment = Alignment.Center) {
            Icon(ic, null, tint = if (on) (if (col == Color.White) Color.Black else col) else Color.White, modifier = Modifier.size(24.dp))
        }
        Text(label, color = if (on) Color.White else Color(0xFFC7C7CC), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp), maxLines = 1)
    }
}

/** Dónde ver (JustWatch vía TMDB) */
@Composable
private fun Providers(m: Title) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    if (m.tmdb == 0 || !m.full) return
    val p = m.prov
    val ctx = LocalContext.current
    Block("Dónde ver") {
        if (p == null) { Text("No aparece en plataformas de España ahora mismo.", color = C.dim, fontSize = 14.sp); return@Block }
        Platforms.onMine(m.key)?.let { (n, _) ->
            Row(Modifier.padding(top = 2.dp, bottom = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x1F30D158)).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.check, null, tint = C.green, modifier = Modifier.size(15.dp)); Text("Puedes verla ya en tu $n", color = C.green, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 7.dp))
            }
        }
        val link = p.strOrNull("link") ?: "https://www.themoviedb.org"
        var any = false
        listOf("Incluida en" to listOf("flatrate", "free", "ads"), "Alquiler" to listOf("rent"), "Compra" to listOf("buy")).forEach { (t, keys) ->
            val l = keys.flatMap { p.optJSONArray(it).objects() }.distinctBy { it.optInt("provider_id") }.take(10)
            if (l.isNotEmpty()) {
                any = true
                // .pgrp: etiqueta de 84 a la izquierda y logos de 40 (radio 10)
                Row(Modifier.padding(top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text(t, color = C.dim, fontSize = 12.5.sp, modifier = Modifier.width(96.dp))
                  FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    l.forEach { x ->
                        val mine = x.optInt("provider_id") in Store.myProv
                        Box(Modifier.requiredSize(40.dp).clip(RoundedCornerShape(10.dp)).then(if (mine) Modifier.border(2.dp, C.green, RoundedCornerShape(10.dp)) else Modifier)
                            .clickable { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) } catch (e: Exception) { } }) {
                            Img(Tmdb.IMG + "w92" + x.str("logo_path"), Modifier.fillMaxSize())
                        }
                    }
                  }
                }
            }
        }
        if (!any) Text("No aparece en plataformas de España ahora mismo.", color = C.dim, fontSize = 14.sp)
        Text("Disponibilidad en España · datos de JustWatch", color = C.faint, fontSize = 11.5.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Tu diario de esta ficha: visionados, notas y re-visionados */
@Composable
private fun DiaryBlock(m: Title) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val k = m.key; val l = Store.diaryOf(k)
    if (l.isEmpty() && k !in Store.watched) return
    Block("Tu diario", "${l.size} visionado${if (l.size == 1) "" else "s"}") {
        if (l.isNotEmpty()) Group(Modifier, inSheet = true) {
            l.forEachIndexed { i, x ->
                Row(Modifier.fillMaxWidth().clickable { Ui.sheet = Sheet.DiaryEdit(x.id) }.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (x.d.isNotEmpty()) Dates.shortW(x.d) else "Sin fecha", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(84.dp))
                    Column(Modifier.weight(1f)) {
                        val tags = listOfNotNull(if (x.r > 0) "★".repeat(x.r) else null, if (i < l.size - 1) "Re-visionado" else if (l.size > 1) "Primera vez" else null)
                        if (tags.isNotEmpty()) Text(tags.joinToString("  "), color = C.star, fontSize = 12.5.sp)
                        Text(x.note.ifEmpty { "Añadir reseña…" }, color = if (x.note.isEmpty()) C.faint else C.dim, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Ic.chev, null, tint = C.faint, modifier = Modifier.size(15.dp))
                }
            }
        }
        Box(Modifier.padding(top = 10.dp)) {
            PillBtn(if (l.isNotEmpty()) "Volver a verla" else "Apuntar cuándo la viste", Ic.rewatch) {
                Cloud0.launch {
                    val c = Ui.askWhen(if (l.isNotEmpty()) "¿Cuándo la volviste a ver?" else "¿Cuándo la viste?", m.title, if (m.isSerie) null else m.date) ?: return@launch
                    val st = stampOf(c, m.date)
                    Store.diaryAdd(k, st); if (k !in Store.watched) Store.setWatched(k, st) else Store.logAct(k, "watched")
                    Store.save(); Ui.show("Apuntado en tu diario")
                }
            }
        }
    }
}

/** Episodios: progreso, navegador T/E y tarjeta del episodio */
@Composable
private fun Episodes(m: Title) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val k = m.key; val ss = m.seasons!!
    val w = Store.watchedCount(k); val a = Store.airedCount(m)
    var eps by remember(k, Ui.curSeason) { mutableStateOf(Tmdb.seasonCached(m, Ui.curSeason)) }
    var failed by remember(k, Ui.curSeason) { mutableStateOf(false) }
    LaunchedEffect(k, Ui.curSeason) { if (eps == null) try { eps = Tmdb.loadSeason(m, Ui.curSeason) } catch (e: Exception) { failed = true } }
    Block("Episodios", "$w de $a vistos") {
        ProgressBar(if (a > 0) w / a.toFloat() else 0f)
        EpvSummary(m)
        val i = ss.indexOfFirst { it.n == Ui.curSeason }
        val canPrev = i > 0 || Ui.curEp > 1; val canNext = i >= 0 && (i < ss.size - 1 || Ui.curEp < ss[i].count)
        val pill = RoundedCornerShape(999.dp)
        Row(Modifier.padding(vertical = 14.dp).widthIn(max = 340.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
            .clip(pill).background(Color(0x8C1E1E22)).border(1.dp, Color(0x24FFFFFF), pill).topLight(.18f, pill).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            NavB(Ic.back, canPrev) { step(m, -1) }
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp)).clickable { Ui.sheet = Sheet.EpiPicker }, contentAlignment = Alignment.Center) {
                Text(buildAnnotatedString {
                    append("T%02d".format(Ui.curSeason))
                    withStyle(SpanStyle(color = Color(0xFF8E8E93), fontWeight = FontWeight.Normal)) { append("  |  ") }
                    append("E${Ui.curEp}")
                }, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .3.sp)
            }
            NavB(Ic.chev, canNext) { step(m, 1) }
        }
        val list = eps
        when {
            failed -> Text("No se pudieron cargar los episodios.", color = C.faint, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            list == null -> Spin()
            list.isEmpty() -> Text("Sin episodios en esta temporada.", color = C.faint, fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
            else -> {
                val ep = list.find { it.n == Ui.curEp } ?: list.first().also { Ui.curEp = it.n }
                EpCard(m, Ui.curSeason, ep)
            }
        }
        Text("Marcar / desmarcar la temporada ${Ui.curSeason}", color = C.blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).clickable { Act.seasonAll(m, Ui.curSeason) }.padding(vertical = 10.dp))
    }
}

private fun step(m: Title, d: Int) {
    val ss = m.seasons ?: return; val i = ss.indexOfFirst { it.n == Ui.curSeason }
    var s = Ui.curSeason; var e = Ui.curEp + d
    if (e < 1) { if (i <= 0) return; s = ss[i - 1].n; e = ss[i - 1].count }
    else if (i >= 0 && e > ss[i].count) { if (i >= ss.size - 1) return; s = ss[i + 1].n; e = 1 }
    Ui.curSeason = s; Ui.curEp = e; Ui.hideSnack()
}

@Composable
private fun NavB(ic: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.size(46.dp).alpha(if (enabled) 1f else .25f).then(if (enabled) Modifier.press(onClick, .86f) else Modifier).clip(CircleShape), contentAlignment = Alignment.Center) {
        Icon(ic, null, tint = C.dim, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun EpCard(m: Title, s: Int, ep: Ep) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val k = m.key; val w = Store.epsOf(k)["${s}x${ep.n}"]; val today = Dates.today()
    val fut = ep.date.isNotEmpty() && ep.date > today
    var reveal by remember(k, s, ep.n) { mutableStateOf(false) }
    val hide = Store.spoil && w == null && !reveal
    val sh = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(sh).background(Color(0x0EFFFFFF)).border(1.dp, Color(0x1AFFFFFF), sh).topLight(.09f, sh)) {
        if (ep.still != null) Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clipToBounds().background(Color(0xFF1A1A1D))) {
            Img(ep.still, Modifier.fillMaxSize().then(if (hide) Modifier.scale(1.1f).blur(18.dp).drawWithContent { drawContent(); drawRect(Color.Black.copy(alpha = .3f)) } else Modifier))
        }
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            Text(("Episodio ${ep.n}" + if (ep.rt > 0) " · ${ep.rt} min" else "").uppercase(), color = Color(0xFF8E8E93), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
            Text(ep.name.ifEmpty { "Episodio ${ep.n}" }, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 23.75.sp, letterSpacing = (-.2).sp,
                modifier = Modifier.padding(vertical = 4.dp).then(if (hide) Modifier.blur(6.dp).alpha(.75f) else Modifier))
            val v = Store.epv[k]?.get("${s}x${ep.n}")
            Text(listOfNotNull(Dates.short(ep.date).ifEmpty { null }, if (fut) "sin emitir" else null, w?.takeIf { it.isNotEmpty() }?.let { "visto ${Dates.shortW(it)}" },
                v?.let { (if (it.r > 0) REACT[it.r - 1].first else "") + if (it.mvp.isNotEmpty()) " MVP: ${it.mvp}" else "" }?.trim()?.ifEmpty { null }).joinToString(" · "),
                color = C.dim, fontSize = 13.sp)
            if (ep.ov.isNotEmpty()) Text(ep.ov, color = Color(0xFFC7C7CC), fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp).then(if (hide) Modifier.blur(6.dp).alpha(.75f) else Modifier))
            if (hide && (ep.ov.isNotEmpty() || ep.still != null)) Row(Modifier.clickable { reveal = true }.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.shield, null, tint = C.blue, modifier = Modifier.size(15.dp)); Text("Mostrar título y sinopsis", color = C.blue, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
            }
        }
        // .epbtn: blanco; visto en verde translúcido; sin emitir en gris
        val done = w != null
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp).fillMaxWidth().heightIn(min = 48.dp).then(if (fut) Modifier else Modifier.press({ Act.tapEpisode(m, s, ep.n) }, .97f)).clip(RoundedCornerShape(16.dp))
            .background(if (done) Color(0x2930D158) else if (fut) Color(0x14FFFFFF) else Color.White),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            val fg = if (fut) Color(0xFF8E8E93) else if (done) C.green else Color.Black
            Icon(if (fut) Ic.clock else if (done) Ic.checks else Ic.check, null, tint = fg, modifier = Modifier.size(18.dp))
            Text(if (fut) "Aún no se ha emitido" else if (done) "Visto" + (w!!.takeIf { it.isNotEmpty() }?.let { " · ${Dates.shortW(it)}" } ?: "") else "Marcar como visto",
                color = fg, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun EpvSummary(m: Title) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val v = Store.epv[m.key]?.values?.toList().orEmpty(); if (v.isEmpty()) return
    val rs = v.filter { it.r > 0 }; val avg = if (rs.isNotEmpty()) rs.sumOf { it.r } / rs.size.toDouble() else 0.0
    val top = v.filter { it.mvp.isNotEmpty() }.groupingBy { it.mvp }.eachCount().entries.sortedByDescending { it.value }.take(3)
    Column(Modifier.padding(top = 10.dp)) {
        if (rs.isNotEmpty()) { val r = REACT[Math.round(avg).toInt().coerceIn(1, 5) - 1]; Text("${r.first} Media de tus episodios: ${r.second} (${rs.size})", color = C.dim, fontSize = 13.sp) }
        if (top.isNotEmpty()) Text("🏆 Tus MVP: " + top.joinToString(", ") { "${it.key} ×${it.value}" }, color = C.dim, fontSize = 13.sp)
    }
}
