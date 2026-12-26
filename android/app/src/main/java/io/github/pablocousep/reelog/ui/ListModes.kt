package io.github.pablocousep.reelog.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.pablocousep.reelog.data.Bus
import io.github.pablocousep.reelog.data.cap
import io.github.pablocousep.reelog.data.Store
import io.github.pablocousep.reelog.data.Title
import io.github.pablocousep.reelog.data.UList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fuente con peso concreto; antes de Android 9 solo hay normal o negrita */
fun weightFace(w: Int): Typeface = if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, w, false) else Typeface.create(Typeface.DEFAULT, if (w >= 600) Typeface.BOLD else Typeface.NORMAL)

/** TIERS de la web */
val TIERS = listOf("S" to 0xFFFF7F7F, "A" to 0xFFFFBF7F, "B" to 0xFFFFE17F, "C" to 0xFFC4F07F, "D" to 0xFF7FC8FF)

/* ---------------- Ordenar: filas con número, carátula y asa para arrastrar ---------------- */

@Composable
fun SortList(L: UList, items: List<Title>) {
    Bus.rev.intValue
    val order = remember(items.map { it.key }) { items.map { it.key }.toMutableStateList() }
    var drag by remember { mutableStateOf<String?>(null) }
    var dy by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 76.dp.toPx() }   // .sortable .lib-row: 8 + carátula de 60 + 8
    val haptic = LocalHapticFeedback.current
    Group(inset = 60.dp) {
        order.forEachIndexed { i, k ->
            val m = Store.item(k) ?: return@forEachIndexed
            key(k) {
                val on = drag == k
                Row(Modifier.fillMaxWidth().height(76.dp).zIndex(if (on) 5f else 0f)
                    .graphicsLayer { if (on) translationY = dy }
                    .then(if (on) Modifier.shadow(18.dp, RoundedCornerShape(14.dp)).background(Color(0xEB3C3C42), RoundedCornerShape(14.dp)) else Modifier)
                    .clickable { Ui.open(k) }.padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = C.faint, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(22.dp))
                    Box(Modifier.padding(start = 12.dp)) { Thumb(m, 40.dp, 7.dp) }
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(m.title, color = Color.White, fontSize = 17.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${m.year} · ${cap(m.type)}", color = C.dim, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                    Box(Modifier.size(34.dp, 40.dp).pointerInput(k) {
                        detectDragGestures(
                            onDragStart = { drag = k; dy = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                            onDragEnd = {
                                drag = null; dy = 0f
                                val ids = order.toList()
                                if (ids != items.map { it.key }) {
                                    val rest = L.items.filter { it !in ids }
                                    L.items.clear(); L.items.addAll(ids + rest); L.manual = true; Store.save(); Ui.show("Orden guardado")
                                }
                            },
                            onDragCancel = { drag = null; dy = 0f },
                            onDrag = { ch, d ->
                                ch.consume(); dy += d.y
                                val idx = order.indexOf(k)
                                if (dy > rowPx / 2 && idx < order.size - 1) { order.add(idx + 1, order.removeAt(idx)); dy -= rowPx }
                                else if (dy < -rowPx / 2 && idx > 0) { order.add(idx - 1, order.removeAt(idx)); dy += rowPx }
                            })
                    }, contentAlignment = Alignment.Center) { Icon(Ic.grip, "Mover", tint = C.faint, modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

/* ---------------- Tier list: filas S–D y «Sin clasificar»; tocar y tocar fila, o mantener pulsado y arrastrar ---------------- */

private class TierDrag { var k by mutableStateOf<String?>(null); var off by mutableStateOf(Offset.Zero); var at = Offset.Zero; var over by mutableStateOf<String?>(null); var block = 0L }

@Composable
fun TierBoard(L: UList, items: List<Title>) {
    Bus.rev.intValue
    val st = remember { TierDrag() }
    val zones = remember { HashMap<String, Rect>() }
    val haptic = LocalHapticFeedback.current
    fun tierOf(k: String) = L.tiers.optString(k, "").takeIf { t -> TIERS.any { it.first == t } } ?: ""
    fun setTier(k: String, t: String) { if (t.isNotEmpty()) L.tiers.put(k, t) else L.tiers.remove(k); Ui.tierSel = null; Store.save() }
    fun zoneAt(p: Offset) = zones.entries.firstOrNull { it.value.contains(p) }?.key
    fun tapZone(t: String) { val s = Ui.tierSel ?: return; if (System.currentTimeMillis() - st.block < 450) return; setTier(s, t) }

    @Composable
    fun TCard(m: Title) {
        val sel = Ui.tierSel == m.key; val dragging = st.k == m.key
        var origin by remember { mutableStateOf(Offset.Zero) }
        Box(Modifier.width(56.dp).aspectRatio(2f / 3f).zIndex(if (dragging) 10f else if (sel) 2f else 0f)
            .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
            .graphicsLayer {
                if (dragging) { translationX = st.off.x; translationY = st.off.y; scaleX = 1.08f; scaleY = 1.08f; rotationZ = -2f }
                else if (sel) { scaleX = 1.08f; scaleY = 1.08f }
            }
            .then(if (sel || dragging) Modifier.shadow(12.dp, RoundedCornerShape(7.dp)).border(2.dp, Color.White, RoundedCornerShape(7.dp)) else Modifier)
            .clip(RoundedCornerShape(7.dp)).background(C.elev2)
            .pointerInput(m.key) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { p -> st.k = m.key; st.off = Offset.Zero; st.at = origin + p; Ui.tierSel = null; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDrag = { ch, d -> ch.consume(); st.off += d; val z = zoneAt(st.at + st.off); if (z != st.over) st.over = z },
                    onDragEnd = { val z = zoneAt(st.at + st.off); val k = st.k; st.k = null; st.over = null; st.block = System.currentTimeMillis(); if (k != null && z != null) setTier(k, z) },
                    onDragCancel = { st.k = null; st.over = null })
            }
            .clickable { if (System.currentTimeMillis() - st.block >= 450) Ui.tierSel = if (Ui.tierSel == m.key) null else m.key }) {
            Placeholder(m, 18.dp); Img(m.poster, Modifier.fillMaxSize())
        }
    }

    @Composable
    fun Zone(t: String, modifier: Modifier, empty: @Composable () -> Unit = {}) {
        val ms = items.filter { tierOf(it.key) == t }
        FlowRow(modifier.onGloballyPositioned { zones[t] = it.boundsInRoot() }
            .background(if (st.over == t) Color(0x24FFFFFF) else Color.Transparent)
            .clickable(enabled = Ui.tierSel != null) { tapZone(t) }.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ms.forEach { m -> key(m.key) { TCard(m) } }
            if (ms.isEmpty()) empty()
        }
    }

    val dragTier = st.k?.let { tierOf(it) }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TIERS.forEach { (t, c) ->
            val sh = RoundedCornerShape(14.dp)
            // La etiqueta ocupa todo el alto de la fila (que crece con las carátulas)
            Box(Modifier.fillMaxWidth().heightIn(min = 96.dp).zIndex(if (dragTier == t) 5f else 0f).background(Color(0x0DFFFFFF), sh).border(1.dp, Color(0x14FFFFFF), sh)) {
                Zone(t, Modifier.fillMaxWidth().padding(start = 52.dp).heightIn(min = 96.dp))
                Box(Modifier.matchParentSize()) {
                    Box(Modifier.width(52.dp).fillMaxHeight().background(Color(c), RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)).clickable { tapZone(t) }, contentAlignment = Alignment.Center) {
                        Text(t, color = Color(0xFF111111), fontSize = 26.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
        Column(Modifier.padding(top = 14.dp)) {
            Text("Sin clasificar", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(if (Ui.tierSel != null) "Ahora toca una fila para moverla" else "Mantén pulsada una carátula y arrástrala, o tócala y luego toca una fila",
                color = C.dim, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 3.dp))
        }
        val dash = with(LocalDensity.current) { floatArrayOf(5.dp.toPx(), 4.dp.toPx()) }
        Zone("", Modifier.fillMaxWidth().heightIn(min = 110.dp).zIndex(if (dragTier == "") 5f else 0f).drawBehind {
            drawRoundRect(Color(0x2EFFFFFF), cornerRadius = CornerRadius(14.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(dash)))
        }) { Text("¡Todo clasificado!", color = C.faint, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 30.dp, horizontal = 10.dp)) }
    }
}

/* ---------------- Exportar la tier list como imagen (drawTier de la web) ---------------- */

suspend fun tierImage(ctx: Context, L: UList, items: List<Title>, withImgs: Boolean = true): Bitmap = withContext(Dispatchers.Default) {
    val W = 1080; val lab = 140f; val pad = 28f; val pw = 112f; val ph = 168f; val gap = 10f
    val per = ((W - pad * 2 - lab - gap) / (pw + gap)).toInt()
    val rows = TIERS.map { (t, c) -> Triple(t, c, items.filter { L.tiers.optString(it.key) == t }) }
    val hs = rows.map { maxOf(1, (it.third.size + per - 1) / per) * (ph + gap) + gap }
    val head = 150f; val foot = 70f
    val H = (head + hs.sum() + (rows.size - 1) * 6 + foot).toInt()
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val x = Canvas(bmp)
    x.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, 0f, H.toFloat(), 0xFF17171A.toInt(), 0xFF050505.toInt(), Shader.TileMode.CLAMP) })
    fun font(size: Float, w: Int, col: Int, al: Paint.Align = Paint.Align.LEFT) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; color = col; textAlign = al; typeface = weightFace(w) }
    x.drawText(if (L.name.length > 32) L.name.take(31) + "…" else L.name, pad, 86f, font(54f, 800, 0xFFFFFFFF.toInt()))
    x.drawText("Tier list · ${rows.sumOf { it.third.size }} títulos", pad, 126f, font(26f, 600, 0xFFA1A1A6.toInt()))
    val imgs = HashMap<String, Bitmap?>()
    if (withImgs) items.filter { L.tiers.has(it.key) }.forEach { m -> imgs[m.key] = loadBmp(ctx, m.poster?.replace("/w342/", "/w185/")) }
    var y = head
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    fun round(l: Float, t: Float, r: Float, b: Float, rl: Float, rr: Float) = Path().apply {
        addRoundRect(RectF(l, t, r, b), floatArrayOf(rl, rl, rr, rr, rr, rr, rl, rl), Path.Direction.CW) }
    rows.forEachIndexed { i, (t, c, ms) ->
        val h = hs[i]
        fill.color = c.toInt(); x.drawPath(round(pad, y, pad + lab, y + h, 16f, 0f), fill)
        val lp = font(64f, 900, 0xFF111111.toInt(), Paint.Align.CENTER)
        x.drawText(t, pad + lab / 2, y + h / 2 - (lp.descent() + lp.ascent()) / 2 + 2, lp)
        fill.color = 0xFF1C1C1F.toInt(); x.drawPath(round(pad + lab, y, W - pad, y + h, 0f, 16f), fill)
        ms.forEachIndexed { j, m ->
            val cx = pad + lab + gap + (j % per) * (pw + gap); val cy = y + gap + (j / per) * (ph + gap)
            x.save(); x.clipPath(round(cx, cy, cx + pw, cy + ph, 10f, 10f))
            val im = imgs[m.key]
            if (im != null) x.drawBitmap(im, null, RectF(cx, cy, cx + pw, cy + ph), Paint(Paint.FILTER_BITMAP_FLAG))
            else {
                fill.color = 0xFF2C2C30.toInt(); x.drawRect(cx, cy, cx + pw, cy + ph, fill)
                val tp = font(15f, 700, 0xFFE5E5EA.toInt(), Paint.Align.CENTER)
                wrap(tp, m.title, pw - 12).take(5).forEachIndexed { n, l -> x.drawText(l, cx + pw / 2, cy + 12 + 15 + n * 19, tp) }
            }
            x.restore()
        }
        y += h + 6
    }
    x.drawText("Hecho con LogEmAll", W - pad, H - 28f, font(22f, 600, 0xFF6E6E73.toInt(), Paint.Align.RIGHT))
    bmp
}

/** exportTier de la web: crea la imagen y abre la hoja para compartirla o guardarla */
fun exportTier(scope: kotlinx.coroutines.CoroutineScope, ctx: Context, L: UList, items: List<Title>) {
    if (items.none { L.tiers.has(it.key) }) { Ui.show("Clasifica algún título primero"); return }
    Ui.show("Creando imagen…")
    scope.launch {
        val b = try { tierImage(ctx, L, items) } catch (e: Exception) { try { tierImage(ctx, L, items, false) } catch (e2: Exception) { null } }
        if (b == null) { Ui.show("No se pudo crear la imagen"); return@launch }
        val slug = java.text.Normalizer.normalize(L.name.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("[^a-z0-9 ]"), "").trim().replace(Regex(" +"), "-")
        ShareImg.bmp = b; ShareImg.name = "tierlist-${slug.ifEmpty { "reelog" }}.png"; Ui.sheet = Sheet.ShareImage("Tier list")
    }
}
