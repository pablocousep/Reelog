package io.github.pablocousep.reelog.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.pablocousep.reelog.data.Dates
import io.github.pablocousep.reelog.data.Imdb
import io.github.pablocousep.reelog.data.Platforms
import io.github.pablocousep.reelog.data.Store
import io.github.pablocousep.reelog.data.Title
import io.github.pablocousep.reelog.data.cap

/* ---------- Colores (los de la web: --bg, --accent, --star…) ---------- */
object C {
    val bg = Color(0xFF000000)
    val elev = Color(0xFF141414)
    val elev2 = Color(0xFF1F1F1F)
    val line = Color(0xFF2A2A2A)
    val accent = Color(0xFFFF453A)
    val blue = Color(0xFF0A84FF)
    val text = Color.White
    val dim = Color(0xFFA1A1A6)
    val faint = Color(0xFF6E6E73)
    val star = Color(0xFFF5C518)
    val green = Color(0xFF30D158)
    val sheet = Color(0xFF161618)
    val sheetRow = Color(0xFF1F1F22)
    val glass = Color(0x14FFFFFF)
    val glassLine = Color(0x1AFFFFFF)
}

@Composable
fun ReelogTheme(content: @Composable () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // Texto como el de la web (Roboto, sin el espaciado entre letras ni el interlineado de 24sp de Material)
    val base = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp, letterSpacing = 0.sp, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
    val ty = androidx.compose.material3.Typography().let { t ->
        androidx.compose.material3.Typography(
            displayLarge = t.displayLarge.merge(base), displayMedium = t.displayMedium.merge(base), displaySmall = t.displaySmall.merge(base),
            headlineLarge = t.headlineLarge.merge(base), headlineMedium = t.headlineMedium.merge(base), headlineSmall = t.headlineSmall.merge(base),
            titleLarge = t.titleLarge.merge(base), titleMedium = t.titleMedium.merge(base), titleSmall = t.titleSmall.merge(base),
            bodyLarge = base, bodyMedium = base, bodySmall = base, labelLarge = base, labelMedium = base, labelSmall = base)
    }
    MaterialTheme(colorScheme = darkColorScheme(background = C.bg, surface = C.bg, primary = Color.White, onPrimary = Color.Black, secondary = C.accent), typography = ty, content = content)
}

/** Degradados de relleno mientras no hay carátula (GRADS de la web) */
private val GRADS = listOf(0xFF232526 to 0xFF414345, 0xFF8E0E00 to 0xFF1F1C18, 0xFF0F2027 to 0xFF2C5364, 0xFF42275A to 0xFF734B6D, 0xFF1E130C to 0xFF9A8478,
    0xFF200122 to 0xFF6F0000, 0xFF093028 to 0xFF237A57, 0xFF3A1C71 to 0xFFD76D77, 0xFF16222A to 0xFF3A6073, 0xFF444444 to 0xFF1A1A1A, 0xFF4B134F to 0xFFC94B4B, 0xFF232526 to 0xFF5B2C6F)
fun grad(k: String): Brush { val (a, b) = GRADS[k.sumOf { it.code } % GRADS.size]; return Brush.linearGradient(listOf(Color(a), Color(b))) }

/** Escala al pulsar (los :active de la web) */
@Composable
fun Modifier.press(onClick: () -> Unit, scaleTo: Float = .94f): Modifier {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) scaleTo else 1f, spring(dampingRatio = .55f, stiffness = 600f), label = "press")
    return this.scale(s).clickable(src, null, onClick = onClick)
}

@Composable
fun Img(url: String?, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    if (url == null) return
    var plain by remember(url) { mutableStateOf(false) }   // si falla nuestra copia, la del proveedor
    val src = if (plain) url else io.github.pablocousep.reelog.data.Pics.of(url)
    AsyncImage(model = src, contentDescription = null, contentScale = scale, modifier = modifier,
        onSuccess = { if (src == url) io.github.pablocousep.reelog.data.Pics.shown(url) },
        onError = { if (src != url) { io.github.pablocousep.reelog.data.Pics.drop(url); plain = true } })
}

/** Hueco sin carátula: icono discreto */
@Composable
fun Placeholder(m: Title?, size: Dp = 26.dp) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF1A1A1D)), contentAlignment = Alignment.Center) {
        Icon(if (m?.isGame == true) Ic.pad else if (m?.isBook == true) Ic.book else if (m?.isSerie == true) Ic.tv else Ic.clap, null, tint = Color(0x21FFFFFF), modifier = Modifier.size(minOf(maxWidth * .36f, 46.dp)))
    }
}

@Composable
fun Thumb(m: Title, w: Dp = 56.dp, radius: Dp = 9.dp) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.width(w).aspectRatio(2f / 3f).clip(RoundedCornerShape(radius))) {
        Placeholder(m, 18.dp); Img(m.poster, Modifier.fillMaxSize())
    }
}

/** Carátula (card() de la web): «+» abajo a la derecha (azul si está en pendientes), ✓ rojo si está vista y plataforma arriba a la izquierda */
@Composable
fun PosterCard(m: Title, modifier: Modifier = Modifier.width(112.dp), onOpen: (String) -> Unit, onAdd: (String) -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val wl = m.key in Store.watchlist; val wd = m.key in Store.watched
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).press({ onOpen(m.key) }).clip(RoundedCornerShape(12.dp))) {
            Placeholder(m); Img(m.poster, Modifier.fillMaxSize())
            val addBg by animateColorAsState(if (wl) C.blue else Color(0x99000000), label = "add")
            if (!((m.isGame || m.isBook) && Store.gameState(m.key).let { it.isNotEmpty() && it != "pending" }))
            Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(28.dp).press({ onAdd(m.key) }, .8f).clip(CircleShape).background(addBg)
                .border(1.dp, if (wl) C.blue else Color(0x40FFFFFF), CircleShape), contentAlignment = Alignment.Center) {
                Icon(if (wl) Ic.check else Ic.plus, null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
            if (wd) Icon(if (m.isGame) Ic.trophy else Ic.check, null, tint = if (m.isGame) C.green else C.accent, modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 9.dp).size(16.dp))
            else if (m.isGame && Store.gameState(m.key) == "playing") Box(Modifier.align(Alignment.BottomStart).padding(7.dp).size(28.dp).clip(CircleShape).background(C.green), contentAlignment = Alignment.Center) {
                Icon(Ic.pad, null, tint = Color.Black, modifier = Modifier.size(16.dp))
            }
            else if (m.isBook && Store.gameState(m.key) == "playing") Box(Modifier.align(Alignment.BottomStart).padding(7.dp).size(28.dp).clip(CircleShape).background(BOOK), contentAlignment = Alignment.Center) {
                Icon(Ic.book, null, tint = Color.Black, modifier = Modifier.size(16.dp))
            }
            if (!m.isBook) Platforms.onMine(m.key)?.let { (_, logo) ->
                Box(Modifier.align(Alignment.TopStart).padding(7.dp).size(26.dp).border(1.5.dp, Color(0xD9FFFFFF), RoundedCornerShape(8.dp)).padding(1.5.dp).clip(RoundedCornerShape(7.dp)).background(Color.Black)) {
                    if (logo != null) Img(logo, Modifier.fillMaxSize()) else Icon(Ic.play, null, tint = Color.White, modifier = Modifier.padding(5.dp))
                }
            }
        }
        Text(m.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 1.dp, top = 8.dp))
        Text(if (m.isGame) listOf(m.year, io.github.pablocousep.reelog.data.GPlat.let { g -> g.sorted(m.platforms).sortedByDescending { g.mine(m, it) }.take(2).joinToString(" · ") { g.name(it) } }).filter { it.isNotEmpty() }.joinToString(" · ") else listOf(m.year, cap(m.type)).filter { it.isNotEmpty() }.joinToString(" · "), color = C.faint, fontSize = 11.5.sp, maxLines = 1, modifier = Modifier.padding(start = 1.dp, top = 1.dp))
    }
}

@Composable
fun Rail(items: List<Title>, onOpen: (String) -> Unit, onAdd: (String) -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        itemsIndexed(items, key = { _, m -> m.key }) { _, m -> PosterCard(m, onOpen = onOpen, onAdd = onAdd) }
    }
}

/** Cuadrícula de 3 columnas (para usar dentro de una columna desplazable) */
@Composable
fun Grid(items: List<Title>, onOpen: (String) -> Unit, onAdd: (String) -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { m -> PosterCard(m, Modifier.weight(1f), onOpen, onAdd) }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun SectionTitle(t: String, sub: String? = null, onClick: (() -> Unit)? = null) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // .section { padding: 12px 0 6px } + h2 { 21px/700, -.2px; padding: 0 16px 12px; gap 4px }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.2).sp)
        if (sub != null) Text(sub, color = C.faint, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 8.dp))
        if (onClick != null) Icon(Ic.chev, null, tint = Color(0xFFC7C7CC), modifier = Modifier.padding(start = 4.dp).size(20.dp))
    }
}

@Composable
fun PageTitle(t: String) = Text(t, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.4).sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp))

@Composable
fun SubHead(l: String, r: String? = null, onR: (() -> Unit)? = null) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // .subhead: 13px, gris, padding 0 16px 12px
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(l, color = C.dim, fontSize = 13.sp, modifier = Modifier.weight(1f))
        if (r != null) Text(r, color = if (onR != null) C.blue else C.dim, fontSize = 13.sp, modifier = if (onR != null) Modifier.clickable(onClick = onR) else Modifier)
    }
}

@Composable
fun GHead(t: String) = Text(t.uppercase(), color = C.faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = .9.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp))

/** Control segmentado (.segmented): burbuja que se desliza a la opción activa */
@Composable
fun Segmented(opts: List<Pair<String, String>>, sel: String, onSel: (String) -> Unit, modifier: Modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val shape = RoundedCornerShape(24.dp); val ind = RoundedCornerShape(20.dp)
    val three = opts.size > 2
    BoxWithConstraints(modifier.fillMaxWidth().clip(shape).background(Color(0x0FFFFFFF)).border(1.dp, Color(0x1AFFFFFF), shape).topLight(.08f, shape).padding(4.dp)) {
        val w = maxWidth / opts.size
        val i = opts.indexOfFirst { it.first == sel }.coerceAtLeast(0)
        val x by animateDpAsState(w * i, androidx.compose.animation.core.tween(400, easing = androidx.compose.animation.core.CubicBezierEasing(.22f, 1f, .36f, 1f)), label = "seg")
        val h = if (three) 36.dp else 38.dp
        Box(Modifier.offset(x = x).width(w).height(h).clip(ind).background(Color(0x24FFFFFF)).border(1.dp, Color(0x29FFFFFF), ind).topLight(.25f, ind))
        Row {
            opts.forEach { (id, label) ->
                val c by animateColorAsState(if (id == sel) Color.White else C.dim, label = "segc")
                Box(Modifier.width(w).height(h).clip(ind).clickable { if (id != sel) Haptic.tick(); onSel(id) }, contentAlignment = Alignment.Center) {
                    Text(label, color = c, fontSize = if (three) 14.sp else 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}

@Composable
fun Chip(label: String, on: Boolean, logo: String? = null, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Row(Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Color.White else Color(0x12FFFFFF)).border(1.dp, if (on) Color.White else Color(0x1AFFFFFF), RoundedCornerShape(18.dp))
        .clickable { Haptic.tick(); onClick() }.padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (logo != null) Img(logo, Modifier.padding(end = 6.dp).size(18.dp).clip(RoundedCornerShape(5.dp)))
        Text(label, color = if (on) Color.Black else C.dim, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

private class Seps { var ys = IntArray(0) }

/** Dentro de un grupo de hoja las filas usan el estilo .sheet .lib-row (icono en baldosa de color) */
val LocalSheetRows = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Grupo de filas redondeado (.lib-group), con separador entre filas que empieza en [inset] (.lib-row + .lib-row::before) */
@Composable
fun Group(modifier: Modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), inSheet: Boolean = false, inset: Dp = 60.dp, content: @Composable () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val r = if (inSheet) 16.dp else 28.dp
    val shape = RoundedCornerShape(r)
    val seps = remember { Seps() }
    val lineC = if (inSheet) Color(0x12FFFFFF) else Color(0x17FFFFFF)
    val inset = if (inSheet && inset == 60.dp) 56.dp else inset
    val content2: @Composable () -> Unit = { androidx.compose.runtime.CompositionLocalProvider(LocalSheetRows provides inSheet, content = content) }
    androidx.compose.ui.layout.Layout(content2, modifier.fillMaxWidth().clip(shape).background(if (inSheet) C.sheetRow else Color(0x0EFFFFFF))
        .then(if (inSheet) Modifier else Modifier.border(1.dp, Color(0x1AFFFFFF), shape).topLight(.09f, shape))
        .drawWithContent {
            drawContent()
            val x = inset.toPx()
            seps.ys.forEach { y -> drawRect(lineC, topLeft = androidx.compose.ui.geometry.Offset(x, y.toFloat()), size = androidx.compose.ui.geometry.Size(size.width - x, 1.dp.toPx())) }
        }) { ms, cs ->
        val ps = ms.map { it.measure(cs.copy(minHeight = 0)) }
        val ys = IntArray(maxOf(0, ps.size - 1)); var y = 0
        ps.forEachIndexed { i, p -> if (i > 0) ys[i - 1] = y; y += p.height }
        seps.ys = ys
        layout(cs.maxWidth, y) { var yy = 0; ps.forEach { it.placeRelative(0, yy); yy += it.height } }
    }
}

@Composable
fun Row0(icon: ImageVector?, name: String, sub: String? = null, count: String? = null, chev: Boolean = true, danger: Boolean = false, disabled: Boolean = false,
         lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    if (LocalSheetRows.current) {
        // .sheet .lib-row: alto 52, padding 0 14px, baldosa de 30 (radio 9) con icono de 17, nombre 15/500, subtítulo 12.5 gris
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).alpha(if (disabled) .38f else 1f).then(if (onClick != null && !disabled) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (danger) Arrangement.Center else Arrangement.Start) {
            if (lead != null) lead()
            else if (icon != null) Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(if (danger) Color(0x29FF6961) else Color(0xFF3A3A3D)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = if (danger) Color(0xFFFF6961) else Color.White, modifier = Modifier.size(17.dp))
            }
            Column((if (danger) Modifier else Modifier.weight(1f)).padding(start = 12.dp, top = 10.dp, bottom = 10.dp)) {
                Text(name, color = if (danger) Color(0xFFFF6961) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 18.75.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!sub.isNullOrEmpty()) Text(sub, color = Color(0xFF8E8E93), fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
            }
            if (count != null) Text(count, color = C.dim, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp))
            if (trail != null) trail()
            else if (chev && onClick != null && !danger) Icon(Ic.chev, null, tint = Color(0xFF6E6E73), modifier = Modifier.padding(start = 10.dp).size(18.dp))
        }
        return
    }
    // .lib-row: alto mínimo 58, padding 0 18px, icono de 24 sin fondo, nombre 17.5px, cuenta 16.5px gris, flecha 18 #8e8e93
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).alpha(if (disabled) .38f else 1f).then(if (onClick != null && !disabled) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 18.dp, vertical = if (sub.isNullOrEmpty()) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) lead()
        else if (icon != null) Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (danger) Color(0xFFFF6961) else Color.White, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(name, color = if (danger) Color(0xFFFF6961) else Color.White, fontSize = 17.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!sub.isNullOrEmpty()) Text(sub, color = Color(0xFF8E8E93), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        if (count != null) Text(count, color = C.dim, fontSize = 16.5.sp, modifier = Modifier.padding(start = 8.dp))
        if (trail != null) trail()
        else if (chev && onClick != null) Icon(Ic.chev, null, tint = Color(0xFF8E8E93), modifier = Modifier.padding(start = 10.dp).size(18.dp))
    }
}

@Composable
fun Toggle(on: Boolean) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val x by animateDpAsState(if (on) 20.dp else 0.dp, androidx.compose.animation.core.spring(dampingRatio = .6f, stiffness = 500f), label = "tgl")
    val bg by animateColorAsState(if (on) Color.White else Color(0x1FFFFFFF), label = "tglb")
    val kb by animateColorAsState(if (on) Color.Black else Color(0xFF8E8E93), label = "tglk")
    val sh = RoundedCornerShape(15.dp)
    val first = remember { mutableStateOf(true) }
    LaunchedEffect(on) { if (first.value) first.value = false else Haptic.tick() }   // al cambiar, no al aparecer
    Box(Modifier.width(50.dp).height(30.dp).clip(sh).background(bg).border(1.dp, if (on) Color.White else Color(0x1AFFFFFF), sh).padding(2.dp)) {
        Box(Modifier.offset(x = x).size(24.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(kb))
    }
}

@Composable
fun Btn(label: String, modifier: Modifier = Modifier, ghost: Boolean = false, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(if (ghost) Color(0x14FFFFFF) else Color.White)
        .then(if (enabled) Modifier.press({ Haptic.tap(); onClick() }, .96f) else Modifier).padding(horizontal = 14.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (danger) C.accent else if (ghost) Color.White else Color.Black, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PillBtn(label: String, icon: ImageVector? = null, big: Boolean = false, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // .pillbtn (15px, 11/22) y .pillbtn.sm (13px, 7/13, icono 14)
    val sh = RoundedCornerShape(22.dp)
    Row(Modifier.press({ Haptic.tap(); onClick() }, .94f).clip(sh).background(Color(0x12FFFFFF)).border(1.dp, Color(0x1FFFFFFF), sh).topLight(.12f, sh)
        .padding(horizontal = if (big) 22.dp else 13.dp, vertical = if (big) 11.dp else 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, tint = Color.White, modifier = Modifier.padding(end = 6.dp).size(14.dp))
        Text(label, color = Color.White, fontSize = if (big) 15.sp else 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun IconBtn(icon: ImageVector, onClick: () -> Unit, badge: Int = 0, size: Dp = 42.dp, dot: Boolean = false) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.size(size).press({ Haptic.tap(); onClick() }, .88f)) {
        Box(Modifier.fillMaxSize().glass(CircleShape, tint = Color(0x612C2C30), fallback = C.elev, border = Color(0x21FFFFFF), blur = 14.dp, sat = 1f, bright = .58f, hi = .16f), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(21.dp))
        }
        // El número va fuera del círculo de cristal (que recorta lo de dentro), asomando por la esquina como en la web
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp).heightIn(min = 17.dp).widthIn(min = 17.dp).clip(RoundedCornerShape(9.dp))
            .background(Color.Black).padding(2.dp).clip(RoundedCornerShape(7.dp)).background(C.accent).padding(horizontal = 3.dp), contentAlignment = Alignment.Center) {
            Text("$badge", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 10.sp)
        }
        // Punto rojo (.nbdot): aparece con un pequeño rebote
        val ds by androidx.compose.animation.core.animateFloatAsState(if (dot) 1f else 0f, androidx.compose.animation.core.spring(.5f, 500f), label = "dot")
        if (ds > 0f) Box(Modifier.align(Alignment.TopEnd).offset(x = (-6).dp, y = 6.dp).size(11.dp).graphicsLayer(scaleX = ds, scaleY = ds)
            .clip(CircleShape).background(Color(0xE6141416)).padding(2.dp).clip(CircleShape).background(C.accent))
    }
}

@Composable
fun Avatar(size: Dp = 42.dp, onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.size(size).press(onClick, .9f).glass(CircleShape, tint = Color.Transparent, fallback = Color(0xFF2A2A2D), border = Color(0x24FFFFFF), blur = 20.dp, sat = 1.4f, hi = .18f)
        .background(Brush.verticalGradient(listOf(Color(0x8C46464C), Color(0x8C28282C)))), contentAlignment = Alignment.Center) {
        val p = Store.photo
        if (p != null && (p.startsWith("http") || p.startsWith("data:"))) AsyncImage(model = photoModel(p), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Ic.person, null, tint = Color(0x8CEBEBF5), modifier = Modifier.size(size - 2.dp))
    }
}

/** Estado vacío con abanico de carátulas reales, titular, texto y botón */
@Composable
fun EmptyState(pool: List<Title>, icon: ImageVector, t: String, p: String, cta: String? = null, onCta: (() -> Unit)? = null) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val ps = pool.filter { it.poster != null }.distinctBy { it.poster }.take(3)
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (ps.size == 3) {
            Box(Modifier.height(150.dp).width(220.dp), contentAlignment = Alignment.Center) {
                listOf(Triple(ps[1], -58f, -10f), Triple(ps[2], 58f, 10f), Triple(ps[0], 0f, 0f)).forEach { (m, dx, rot) ->
                    Box(Modifier.offset(x = dx.dp, y = if (dx == 0f) (-6).dp else 8.dp).androidxRotate(rot).width(86.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp))) {
                        Placeholder(m); Img(m.poster, Modifier.fillMaxSize())
                    }
                }
                Box(Modifier.align(Alignment.BottomCenter).size(44.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = Color.Black, modifier = Modifier.size(22.dp))
                }
            }
        } else Box(Modifier.size(72.dp).clip(CircleShape).background(C.elev), contentAlignment = Alignment.Center) { Icon(icon, null, tint = C.dim, modifier = Modifier.size(32.dp)) }
        Text(t, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))
        Text(p, color = C.dim, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        if (cta != null && onCta != null) Box(Modifier.padding(top = 18.dp)) { Btn(cta, onClick = onCta) }
    }
}

fun Modifier.androidxRotate(deg: Float): Modifier = this.rotate(deg)

@Composable
fun MiniEmpty(icon: ImageVector, t: String) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Row(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x0AFFFFFF)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = C.faint, modifier = Modifier.size(18.dp)); Text(t, color = C.faint, fontSize = 13.5.sp, modifier = Modifier.padding(start = 10.dp))
    }
}

@Composable
fun ProgressBar(pct: Float, modifier: Modifier = Modifier) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(3.dp)).background(C.elev2)) {
        Box(Modifier.fillMaxWidth(pct.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(C.accent))
    }
}

/** Fila de serie con progreso y botón ✓ del siguiente episodio (srow) */
@Composable
fun SeriesRow(m: Title, onOpen: (String) -> Unit, onNext: (String) -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    val n = Store.nextEp(m); val w = Store.watchedCount(m.key); val a = Store.airedCount(m)
    val sub = if (m.seasons == null) "Toca para cargar los episodios" else if (n != null) "Siguiente: T${n.s} · E${n.e}" else if (w > 0) "Al día" else "Sin episodios emitidos"
    CardRow(onClick = { onOpen(m.key) }) {
        Thumb(m)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(m.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = C.dim, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp, bottom = 9.dp))
            ProgressBar(if (a > 0) w / a.toFloat() else 0f)
            if (m.seasons != null) Text("$w de $a episodios", color = C.faint, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (n != null) CheckCircle { onNext(m.key) }
    }
}

@Composable
fun CheckCircle(onClick: () -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // .snext: 40px, rgba(255,255,255,.08), borde .14; al pulsar se pone roja
    val src = remember { MutableInteractionSource() }
    val down by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) .82f else 1f, spring(dampingRatio = .55f, stiffness = 600f), label = "snext")
    val bg by animateColorAsState(if (down) C.accent else Color(0x14FFFFFF), label = "snextc")
    Box(Modifier.size(40.dp).scale(s).clip(CircleShape).background(bg).border(1.dp, Color(0x24FFFFFF), CircleShape).clickable(src, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Ic.check, null, tint = Color.White, modifier = Modifier.size(17.dp))
    }
}

@Composable
fun CardRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    // .srow: rgba(255,255,255,.055), borde .1, inset 0 1px 0 rgba(255,255,255,.09), radio 22, separación 10
    Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().press(onClick, .98f).clip(RoundedCornerShape(22.dp)).background(Color(0x0EFFFFFF))
        .border(BorderStroke(1.dp, Color(0x1AFFFFFF)), RoundedCornerShape(22.dp)).topLight(.09f, RoundedCornerShape(22.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Spin() {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        androidx.compose.material3.CircularProgressIndicator(color = C.dim, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
    }
}

/** Fila de calendario: día, carátula, título y «En N días» */
@Composable
fun CalRow(date: String, m: Title, label: String, onOpen: (String) -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    Row(Modifier.fillMaxWidth().clickable { onOpen(m.key) }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${Dates.dayNum(date)}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(Dates.monShort(date), color = C.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.padding(horizontal = 10.dp)) { Thumb(m, 44.dp, 8.dp) }
        Column(Modifier.weight(1f)) {
            Text(m.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, color = C.dim, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(Dates.inDays(date), color = C.faint, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
fun CalBlock(t: String, rows: List<Triple<String, Title, String>>, emptyTxt: String, onOpen: (String) -> Unit) {
    io.github.pablocousep.reelog.data.Bus.rev.intValue
    GHead(t)
    if (rows.isEmpty()) MiniEmpty(Ic.cal, emptyTxt)
    else Group(inset = 74.dp) { rows.forEach { (d, m, l) -> CalRow(d, m, l, onOpen) } }
}
