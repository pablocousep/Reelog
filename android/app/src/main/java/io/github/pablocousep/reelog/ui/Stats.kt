package io.github.pablocousep.reelog.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.pablocousep.reelog.data.Bus
import io.github.pablocousep.reelog.data.Dates
import io.github.pablocousep.reelog.data.MESES
import io.github.pablocousep.reelog.data.Store
import io.github.pablocousep.reelog.data.Title
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

/* =========================================================================
   Estadísticas (openStats de la web) y «Tu año en Reelog» (openYear)
   ========================================================================= */

private val SMOOTH = CubicBezierEasing(.22f, 1f, .36f, 1f)

private fun parseRt(s: String): Int {
    val h = Regex("(\\d+)\\s*h").find(s)?.groupValues?.get(1)?.toInt() ?: 0
    val m = Regex("(\\d+)\\s*m").find(s)?.groupValues?.get(1)?.toInt() ?: 0
    return h * 60 + m
}
internal fun movieMin(m: Title) = if (m.rtMin > 0) m.rtMin else parseRt(m.runtime).takeIf { it > 0 } ?: 100
private fun epMin(k: String) = Store.item(k)?.epRun?.takeIf { it > 0 } ?: 40

/** Título de bloque dentro de una hoja (.sheet h5) */
@Composable
private fun SH5(t: String) = Text(t.uppercase(), color = Color(0xFF8E8E93), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = .8.sp,
    modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 20.dp, bottom = 8.dp))

/** Número que sube desde 0 (countUp) */
@Composable
private fun CountUp(to: Double, dec: Boolean, size: Int = 25) {
    val a = remember(to) { Animatable(0f) }
    LaunchedEffect(to) { a.animateTo(1f, tween(700, easing = CubicBezierEasing(.33f, 1f, .68f, 1f))) }
    val txt = if (to.isNaN()) "–" else { val v = to * a.value; if (dec) String.format(java.util.Locale.US, "%.1f", v) else Math.round(v).toString() }
    Text(txt, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.ExtraBold)
}

/** Progreso de la animación de las barras (arrancan a los 120 ms, como en la web) */
@Composable
private fun grow(): Float {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(120); a.animateTo(1f, tween(800, easing = SMOOTH)) }
    return a.value
}

/** Histograma (.hist): columnas con el valor encima y la etiqueta debajo */
@Composable
private fun Hist(v: List<Int>, labels: List<String>) {
    val mx = maxOf(1, v.maxOrNull() ?: 1); val g = grow()
    Row(Modifier.fillMaxWidth().height(120.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        v.forEachIndexed { i, n ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.height(15.dp)) { if (n > 0) Text("$n", color = C.dim, fontSize = 11.sp) }
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color(0x0AFFFFFF)), contentAlignment = Alignment.BottomCenter) {
                    val f = n.toFloat() / mx
                    if (n > 0) Box(Modifier.fillMaxWidth().fillMaxHeight((maxOf(.04f, f) * g).coerceIn(0f, 1f)).clip(RoundedCornerShape(6.dp)).background(Color.White))
                }
                Text(labels[i], color = C.faint, fontSize = 10.5.sp, maxLines = 1, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
fun StatsSheet() {
    Bus.rev.intValue
    H3("Estadísticas")
    val w = Store.watched.filter { !it.startsWith("g") && !io.github.pablocousep.reelog.data.Books.isKey(it) }.mapNotNull { Store.item(it) }   // los juegos tendrán sus propias estadísticas
    val mv = w.filter { !it.isSerie }; val sr = w.count { it.isSerie }
    val epN = Store.eps.keys.sumOf { Store.watchedCount(it) }
    val rs = Store.ratings.filter { !it.key.startsWith("g") && !io.github.pablocousep.reelog.data.Books.isKey(it.key) }.values.filter { it > 0 }
    val avg = if (rs.isEmpty()) Double.NaN else rs.average()
    val hours = (mv.sumOf { movieMin(it) } + Store.eps.keys.sumOf { Store.watchedCount(it) * epMin(it) }) / 60.0
    val g = HashMap<String, Int>(); w.forEach { m -> m.genres.forEach { g[it] = (g[it] ?: 0) + 1 } }
    val top = g.entries.sortedByDescending { it.value }.take(6); val gmx = top.firstOrNull()?.value ?: 1
    val hist = (1..5).map { n -> rs.count { it == n } }
    // Últimos 12 meses
    val keys = (11 downTo 0).map { i -> Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, -i) } }
    val mk = keys.map { "%04d-%02d".format(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1) }
    val mn = IntArray(12)
    fun bump(v: String?) { val d = Dates.stampDay(v) ?: return; val i = mk.indexOf(d.take(7)); if (i >= 0) mn[i]++ }
    mv.forEach { bump(Store.watchedAt[it.key]) }; Store.eps.values.forEach { o -> o.values.forEach(::bump) }
    val mvp = HashMap<Pair<String, String>, Int>()
    Store.epv.forEach { (k, o) -> o.values.forEach { v -> if (v.mvp.isNotEmpty()) (v.mvp to k).let { mvp[it] = (mvp[it] ?: 0) + 1 } } }
    val mtop = mvp.entries.sortedByDescending { it.value }.take(5)

    // .yrbtn: acceso a «Tu año en Reelog»
    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(18.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF5E2A7A), Color(0xFF1D3A6B)), Offset(0f, 0f), Offset(1000f, 400f)))
        .press({ Ui.sheet = Sheet.Year(null) }, .97f).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Ic.spark, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text("Tu año en Reelog", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 12.dp))
        Icon(Ic.chev, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
    // .stats: 6 casillas en 3 columnas
    val cells = listOf(Triple(Math.round(hours).toDouble(), "Horas vistas", false), Triple(Math.round(hours / 24 * 10) / 10.0, "Días en total", true),
        Triple(epN.toDouble(), "Episodios", false), Triple(mv.size.toDouble(), "Películas vistas", false), Triple(sr.toDouble(), "Series vistas", false), Triple(avg, "Tu nota media", true))
    Column(verticalArrangement = Arrangement.spacedBy(11.dp), modifier = Modifier.padding(bottom = 2.dp)) {
        cells.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                row.forEach { (n, l, dec) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(C.sheetRow).padding(horizontal = 10.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CountUp(n, dec)
                        Text(l, color = C.dim, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp), maxLines = 1)
                    }
                }
            }
        }
    }
    SH5("Últimos 12 meses")
    Hist(mn.toList(), keys.map { MESES[it.get(Calendar.MONTH)].take(1).uppercase() })
    SH5("Cómo puntúas")
    if (rs.isNotEmpty()) Hist(hist, listOf("★", "★★", "★★★", "★★★★", "★★★★★"))
    else P("Puntúa títulos y aquí verás cómo repartes tus estrellas.")
    SH5("Géneros que más ves")
    if (top.isEmpty()) P("Marca títulos como vistos y aquí verás tus géneros favoritos.")
    else { val gr = grow(); top.forEach { (n, c) ->
        Column(Modifier.padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Text(n, color = Color.White, fontSize = 14.5.sp, modifier = Modifier.weight(1f)); Text("$c", color = C.dim, fontSize = 14.5.sp)
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF262626))) {
                Box(Modifier.fillMaxWidth(c.toFloat() / gmx * gr).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(Color.White))
            }
        }
    } }
    if (mtop.isNotEmpty()) {
        SH5("Tus MVP")
        mtop.forEach { (id, c) ->
            val m = Store.item(id.second)
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Text(buildAnnotatedString {
                    append("🏆 ${id.first}")
                    if (m != null) withStyle(SpanStyle(color = C.faint, fontSize = 12.sp)) { append("  ${m.title}") }
                }, color = Color.White, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                Text("$c", color = C.dim, fontSize = 14.5.sp)
            }
        }
    }
    Text("Las horas son aproximadas: se usa la duración de cada película y la duración típica de los episodios de cada serie.",
        color = Color(0xFF8E8E93), fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 14.dp))
}

/* ---------------- Tu año ---------------- */

class YearData(val y: String, val movies: Int, val eps: Int, val series: Int, val hours: Int, val months: IntArray, val genres: List<String>,
               val topSeries: List<Pair<Title, Int>>, val best: List<Title>, val first: Title?, val last: Title?, val rewatch: Int)

fun yearData(y: String): YearData {
    fun inY(s: String?) = Dates.stampDay(s)?.take(4) == y
    val movies = Store.diary.filter { inY(it.d) && Store.item(it.k)?.type == "película" }
    val epBy = LinkedHashMap<String, Int>()
    Store.eps.forEach { (k, o) -> o.values.forEach { v -> if (inY(v)) epBy[k] = (epBy[k] ?: 0) + 1 } }
    val min = movies.sumOf { movieMin(Store.item(it.k)!!) } + epBy.entries.sumOf { (k, n) -> n * epMin(k) }
    val months = IntArray(12)
    movies.forEach { months[Dates.stampDay(it.d)!!.substring(5, 7).toInt() - 1]++ }
    Store.eps.values.forEach { o -> o.values.forEach { v -> if (inY(v)) months[Dates.stampDay(v)!!.substring(5, 7).toInt() - 1]++ } }
    val g = HashMap<String, Int>()
    movies.forEach { x -> Store.item(x.k)!!.genres.forEach { g[it] = (g[it] ?: 0) + 1 } }
    epBy.forEach { (k, n) -> Store.item(k)?.genres?.forEach { g[it] = (g[it] ?: 0) + (n + 3) / 4 } }
    val topSeries = epBy.entries.filter { Store.item(it.key) != null }.sortedByDescending { it.value }.take(3).map { Store.item(it.key)!! to it.value }
    fun r(x: io.github.pablocousep.reelog.data.Diary) = if (x.r > 0) x.r else Store.ratings[x.k] ?: 0
    val best = movies.filter { r(it) >= 4 }.sortedByDescending { r(it) }.mapNotNull { Store.item(it.k) }.distinct().take(3)
    val sorted = movies.sortedBy { it.d }
    return YearData(y, movies.size, epBy.values.sum(), epBy.size, Math.round(min / 60.0).toInt(), months,
        g.entries.sortedByDescending { it.value }.take(3).map { it.key }, topSeries, best,
        sorted.firstOrNull()?.let { Store.item(it.k) }, sorted.lastOrNull()?.let { Store.item(it.k) }, movies.size - movies.map { it.k }.toSet().size)
}

fun yearsWithData(): List<String> {
    val ys = sortedSetOf<String>()
    Store.diary.filter { !it.k.startsWith("g") && !io.github.pablocousep.reelog.data.Books.isKey(it.k) }.forEach { Dates.stampDay(it.d)?.let { d -> ys.add(d.take(4)) } }
    Store.eps.values.forEach { o -> o.values.forEach { v -> Dates.stampDay(v)?.let { d -> ys.add(d.take(4)) } } }
    ys.add(Calendar.getInstance().get(Calendar.YEAR).toString())
    return ys.toList().reversed()
}

@Composable
private fun YrCard(modifier: Modifier = Modifier, bg: Brush = Brush.linearGradient(listOf(C.sheetRow, C.sheetRow)), content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 18.dp, vertical = 16.dp), content = content)

@Composable
private fun YrLabel(t: String) = Text(t, color = Color(0xFFA1A1A6), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun YrPoster(m: Title, modifier: Modifier) = Box(modifier.aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A2A2D)).press({ Ui.open(m.key) }, .96f)) {
    Placeholder(m); Img(m.poster, Modifier.fillMaxSize())
}

@Composable
fun YearSheet(y0: String?) {
    Bus.rev.intValue
    val ys = remember { yearsWithData() }
    var y by remember { mutableStateOf(y0 ?: ys.first()) }
    val d = remember(y, Bus.rev.intValue) { yearData(y) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // .yrhead: título grande y chips de años
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 2.dp, end = 44.dp, top = 6.dp, bottom = 14.dp)) {
            Text("Tu año en Reelog", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-.3).sp, modifier = Modifier.padding(bottom = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { ys.forEach { z -> Chip(z, z == y) { y = z } } }
        }
        Box(Modifier.align(Alignment.TopEnd)) { SheetClose() }
    }
    if (d.movies == 0 && d.eps == 0) {
        Text("Aún no hay nada visto en ${d.y}.\nMarca películas y episodios y aquí aparecerá tu resumen.", color = C.dim, fontSize = 14.sp, lineHeight = 20.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp))
        return
    }
    YrCard(bg = Brush.linearGradient(0f to Color(0xFF6B2A8A), .6f to Color(0xFF1D3A6B), 1f to Color(0xFF0B2030), start = Offset(0f, 0f), end = Offset(900f, 900f))) {
        YrLabel("${d.y} delante de la pantalla")
        Row(verticalAlignment = Alignment.Bottom) {
            CountUp(d.hours.toDouble(), false, 62)
            Text(" horas", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
        }
        Text("Unos ${Math.round(d.hours / 24.0 * 10) / 10.0} días seguidos".replace(".0 ", " "), color = Color(0xFFE5E5EA), fontSize = 13.5.sp)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        YrCard(Modifier.weight(1f)) {
            Text("${d.movies}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
            YrLabel("película${if (d.movies == 1) "" else "s"}" + if (d.rewatch > 0) " · ${d.rewatch} re-visionado${if (d.rewatch == 1) "" else "s"}" else "")
        }
        YrCard(Modifier.weight(1f)) {
            Text("${d.eps}", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
            YrLabel("episodios de ${d.series} serie${if (d.series == 1) "" else "s"}")
        }
    }
    d.topSeries.firstOrNull()?.let { (m, n) ->
        YrCard {
            YrLabel("Tu serie del año")
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                YrPoster(m, Modifier.width(76.dp))
                Column(Modifier.padding(start = 14.dp)) {
                    Text(m.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("$n episodios", color = C.green, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp, bottom = 6.dp))
                    d.topSeries.drop(1).forEach { (t, c) -> Text("${t.title} · $c", color = Color(0xFFA1A1A6), fontSize = 12.5.sp) }
                }
            }
        }
    }
    if (d.best.isNotEmpty()) YrCard {
        YrLabel("Lo que más te gustó")
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            d.best.forEach { m -> Column(Modifier.weight(1f)) {
                YrPoster(m, Modifier.fillMaxWidth())
                Text(m.title, color = Color(0xFFC7C7CC), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
            } }
            repeat(3 - d.best.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (d.genres.isNotEmpty()) YrCard {
        YrLabel("Tus géneros")
        Text(d.genres.joinToString(" · "), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 2.dp))
    }
    val mx = maxOf(1, d.months.max()); val bm = d.months.indexOf(d.months.max())
    YrCard {
        Text(buildAnnotatedString { append("Tu mes con más visionados: "); withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append(MESES[bm]) } },
            color = Color(0xFFA1A1A6), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        val g = grow()
        Row(Modifier.fillMaxWidth().height(90.dp).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            d.months.forEachIndexed { i, v ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.Bottom)) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        val f = maxOf(if (v > 0) .06f else .02f, v.toFloat() / mx)
                        Box(Modifier.fillMaxWidth().fillMaxHeight(f * g).clip(RoundedCornerShape(5.dp)).background(if (i == bm) Color(0xFFBF5AF2) else Color(0xFF3A3A3D)))
                    }
                    Text(MESES[i].take(1).uppercase(), color = C.faint, fontSize = 10.sp)
                }
            }
        }
    }
    if (d.first != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOfNotNull(d.first to "La primera del año", d.last?.takeIf { it != d.first }?.let { it to "La última (por ahora)" }).forEach { (m, l) ->
            YrCard(Modifier.weight(1f)) {
                YrPoster(m, Modifier.width(60.dp)); Spacer(Modifier.height(6.dp)); YrLabel(l)
                Text(m.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (d.last == null || d.last == d.first) Spacer(Modifier.weight(1f))
    }
    Btn("Crear imagen para compartir", Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Ui.show("Creando imagen…")
        scope.launch {
            val bmp = try { yearImage(ctx, d) } catch (e: Exception) { null }
            if (bmp == null) Ui.show("No se pudo crear la imagen") else { ShareImg.bmp = bmp; ShareImg.name = "reelog-${d.y}.png"; Ui.sheet = Sheet.ShareImage("Tu año en Reelog") }
        }
    }
}

@Composable
private fun SheetClose() = Box(Modifier.size(34.dp).press({ Ui.sheet = null }, .9f).clip(androidx.compose.foundation.shape.CircleShape).background(Color(0xFF2A2A2D)), contentAlignment = Alignment.Center) {
    Icon(Ic.x, "Cerrar", tint = Color(0xFFC7C7CC), modifier = Modifier.size(15.dp))
}

/* ---------------- Imagen para compartir (yearImage) ---------------- */

object ShareImg { var bmp: Bitmap? = null; var name = "reelog.png" }

internal suspend fun loadBmp(ctx: Context, url: String?): Bitmap? = if (url == null) null else try {
    val r = SingletonImageLoader.get(ctx).execute(ImageRequest.Builder(ctx).data(io.github.pablocousep.reelog.data.Pics.of(url)).allowHardware(false).build())
    (r as? SuccessResult)?.image?.toBitmap()
} catch (e: Exception) { null }

internal fun wrap(p: Paint, t: String, max: Float): List<String> {
    val out = mutableListOf<String>(); var l = ""
    t.split(" ").forEach { w -> val n = if (l.isEmpty()) w else "$l $w"; if (p.measureText(n) > max && l.isNotEmpty()) { out.add(l); l = w } else l = n }
    if (l.isNotEmpty()) out.add(l); return out
}

suspend fun yearImage(ctx: Context, d: YearData): Bitmap = withContext(Dispatchers.Default) {
    val W = 1080f; val H = 1920f
    val bmp = Bitmap.createBitmap(W.toInt(), H.toInt(), Bitmap.Config.ARGB_8888); val x = Canvas(bmp)
    val bg = Paint().apply { shader = LinearGradient(0f, 0f, W, H, intArrayOf(0xFF2A1033.toInt(), 0xFF101018.toInt(), 0xFF0B2030.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) }
    x.drawRect(0f, 0f, W, H, bg)
    fun pt(c: Int, size: Float, w: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; textSize = size; typeface = weightFace(w) }
    // Logo: el icono de la app
    try {
        val ic = ctx.packageManager.getApplicationIcon(ctx.packageName)
        val lb = Bitmap.createBitmap(82, 82, Bitmap.Config.ARGB_8888); ic.setBounds(0, 0, 82, 82); ic.draw(Canvas(lb))
        x.save(); x.clipPath(Path().apply { addRoundRect(RectF(80f, 96f, 162f, 178f), 20f, 20f, Path.Direction.CW) }); x.drawBitmap(lb, 80f, 96f, null); x.restore()
    } catch (e: Exception) { }
    x.drawText("Reelog", 184f, 152f, pt(0xFFFFFFFF.toInt(), 44f, 800))
    x.drawText("Mi ${d.y} en pantalla", 80f, 300f, pt(0xFFC7C7CC.toInt(), 40f, 700))
    x.drawText("${d.hours}", 72f, 520f, pt(0xFFFFFFFF.toInt(), 220f, 900))
    x.drawText("horas", 80f, 600f, pt(0xFFFFFFFF.toInt(), 64f, 800))
    fun box(y: Float, big: String, small: String) {
        x.drawRoundRect(RectF(80f, y, W - 80f, y + 170f), 36f, 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x14FFFFFF })
        val pb = pt(0xFFFFFFFF.toInt(), 84f, 900); x.drawText(big, 124f, y + 108f, pb)
        x.drawText(small, 124f + pb.measureText(big) + 24f, y + 104f, pt(0xFFC7C7CC.toInt(), 40f, 600))
    }
    box(680f, "${d.movies}", "película${if (d.movies == 1) "" else "s"}")
    box(880f, "${d.eps}", "episodios · ${d.series} serie${if (d.series == 1) "" else "s"}")
    var y = 1110f
    d.topSeries.firstOrNull()?.let { (m, n) ->
        x.drawText("SERIE DEL AÑO", 80f, y, pt(0xFF8E8E93.toInt(), 34f, 700))
        loadBmp(ctx, m.poster)?.let { im ->
            x.save(); x.clipPath(Path().apply { addRoundRect(RectF(80f, y + 30f, 280f, y + 330f), 24f, 24f, Path.Direction.CW) })
            x.drawBitmap(im, null, RectF(80f, y + 30f, 280f, y + 330f), Paint(Paint.FILTER_BITMAP_FLAG)); x.restore()
        }
        val pt2 = pt(0xFFFFFFFF.toInt(), 58f, 800)
        wrap(pt2, m.title, W - 420f).take(3).forEachIndexed { i, l -> x.drawText(l, 320f, y + 110f + i * 66f, pt2) }
        x.drawText("$n episodios", 320f, y + 300f, pt(0xFFC7C7CC.toInt(), 38f, 600))
        y += 400f
    }
    if (d.genres.isNotEmpty()) {
        x.drawText("GÉNEROS", 80f, y, pt(0xFF8E8E93.toInt(), 34f, 700))
        x.drawText(d.genres.joinToString(" · "), 80f, y + 70f, pt(0xFFFFFFFF.toInt(), 52f, 800))
    }
    x.drawText("reelog.netlify.app", 80f, H - 90f, pt(0xFF6E6E73.toInt(), 30f, 600))
    bmp
}

private fun cacheFile(ctx: Context, b: Bitmap, name: String): File {
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    return File(dir, name).apply { outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
}

fun shareImage(ctx: Context, b: Bitmap, name: String) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", cacheFile(ctx, b, name))
    val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(i, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Guarda en Imágenes/Reelog; devuelve null si ha ido bien o el mensaje de error */
fun saveImage(ctx: Context, b: Bitmap, name: String): String? = try {
    if (Build.VERSION.SDK_INT >= 29) {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name); put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Reelog")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: error("sin destino")
        ctx.contentResolver.openOutputStream(uri)!!.use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        null
    } else { shareImage(ctx, b, name); null }
} catch (e: Exception) { "No se pudo guardar la imagen" }

@Composable
fun ShareImageSheet(title: String) {
    Bus.rev.intValue
    val ctx = LocalContext.current
    val b = ShareImg.bmp
    var st by remember { mutableStateOf<String?>(null) }
    H3(title)
    if (b == null) { P("No hay imagen."); return }
    Image(b.asImageBitmap(), null, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp).clip(RoundedCornerShape(14.dp)))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Btn("Compartir", Modifier.weight(1f), ghost = true) { try { shareImage(ctx, b, ShareImg.name) } catch (e: Exception) { st = "No se pudo compartir" } }
        Btn("Guardar imagen", Modifier.weight(1f)) { st = saveImage(ctx, b, ShareImg.name) ?: "Guardada en Imágenes › Reelog" }
    }
    if (st != null) Text(st!!, color = if (st!!.startsWith("No")) C.accent else C.green, fontSize = 13.sp, modifier = Modifier.padding(top = 12.dp))
}
