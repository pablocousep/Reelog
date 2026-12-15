package io.github.pablocousep.reelog

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import io.github.pablocousep.reelog.data.Cloud
import io.github.pablocousep.reelog.data.Dates
import io.github.pablocousep.reelog.data.Kv
import io.github.pablocousep.reelog.data.Net
import io.github.pablocousep.reelog.data.Store
import io.github.pablocousep.reelog.data.Bus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/*
 * Widgets de la pantalla de inicio (se pintan con los datos que la app deja en Notifier.prefs «widgets»):
 *  - NextWidget «A continuación»: las series que estás viendo, con su siguiente episodio, el progreso y ✓ para marcarlo.
 *  - OneWidget «Siguiente episodio»: la serie que estás viendo, con su póster en grande y ✓.
 *  - SoonWidget «Próximamente»: próximos episodios y estrenos de lo que sigues (Hoy, Mañana, vie 19 dic…).
 * El ✓ marca el episodio sin abrir la app (WidgetAction) y lo sube a tu cuenta.
 */
object Widgets {
    private val providers = listOf(NextWidget::class.java, OneWidget::class.java, SoonWidget::class.java)

    fun data(c: Context): JSONObject = try { JSONObject(Notifier.prefs(c).getString("widgets", "") ?: "") } catch (_: Exception) { JSONObject() }

    /** Repinta todos los widgets (descarga en segundo plano los pósters que falten). */
    fun refresh(c: Context, then: (() -> Unit)? = null) {
        val app = c.applicationContext
        Thread({
            try {
                val m = AppWidgetManager.getInstance(app)
                providers.forEach { p ->
                    val ids = m.getAppWidgetIds(ComponentName(app, p)) ?: return@forEach
                    ids.forEach { id -> m.updateAppWidget(id, build(app, p, m, id)) }
                }
            } catch (e: Throwable) { Notifier.error(app, e) }
            then?.invoke()
        }, "reelog-widgets").start()
    }

    fun build(c: Context, p: Class<*>, m: AppWidgetManager, id: Int): RemoteViews = when (p) {
        OneWidget::class.java -> buildOne(c)
        SoonWidget::class.java -> buildSoon(c)
        else -> buildNext(c, m.getAppWidgetOptions(id)?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0)
    }

    /* ---------- Acciones ---------- */

    private fun open(c: Context, extra: String?, value: String?, code: Int): PendingIntent {
        val i = Intent(c, MainActivity::class.java)
            .setAction("io.github.pablocousep.reelog.WIDGET_$code")   // cada botón con su propio intent
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (extra != null) i.putExtra(extra, value)
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun mark(c: Context, o: JSONObject, code: Int): PendingIntent {
        val i = Intent(c, WidgetAction::class.java).setAction(WidgetAction.MARK)
            .putExtra("k", o.optString("k")).putExtra("s", o.optInt("s")).putExtra("e", o.optInt("e"))
        return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /* ---------- Pósters ---------- */

    private fun dir(c: Context) = File(c.cacheDir, "widget").also { it.mkdirs() }
    /** Póster en caché (lo descarga si falta). size: w154 para miniaturas, w342 para el grande. */
    private fun poster(c: Context, url: String, size: String): Bitmap? {
        if (url.isEmpty()) return null
        val u = url.replace(Regex("/w\\d+/|/original/"), "/$size/")
        val f = File(dir(c), size + "_" + u.substringAfterLast('/'))
        if (!f.exists()) try {
            Net.http.newCall(Request.Builder().url(u).build()).execute().use { r ->
                if (r.code == 200) r.body?.bytes()?.let { b -> File(f.path + ".part").apply { writeBytes(b); renameTo(f) } }
            }
        } catch (_: Exception) { }
        return try { BitmapFactory.decodeFile(f.path) } catch (_: Exception) { null }
    }
    /** Miniatura 2:3 con esquinas redondeadas (igual en todas las versiones de Android) */
    private fun thumb(c: Context, url: String): Bitmap? {
        val b = poster(c, url, "w154") ?: return null
        val w = 120; val h = 180
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val sc = maxOf(w / b.width.toFloat(), h / b.height.toFloat())
        val m = android.graphics.Matrix().apply { setScale(sc, sc); postTranslate((w - b.width * sc) / 2, (h - b.height * sc) / 2) }
        val sh = BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(m) }
        Canvas(out).drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = sh })
        return out
    }

    /** Borra pósters de la caché que ya no se usan */
    fun clean(c: Context) {
        val d = data(c); val used = mutableSetOf<String>()
        listOf("next", "soon").forEach { n -> d.optJSONArray(n)?.let { a -> for (i in 0 until a.length()) used += a.getJSONObject(i).optString("img").substringAfterLast('/') } }
        dir(c).listFiles()?.forEach { f -> if (used.none { u -> u.isNotEmpty() && f.name.endsWith(u) } && System.currentTimeMillis() - f.lastModified() > 7 * 86400_000L) f.delete() }
    }

    /* ---------- «A continuación» ---------- */

    private val NROW = intArrayOf(R.id.w_row1, R.id.w_row2, R.id.w_row3)
    private val NIMG = intArrayOf(R.id.w_i1, R.id.w_i2, R.id.w_i3)
    private val NT = intArrayOf(R.id.w_t1, R.id.w_t2, R.id.w_t3)
    private val NE = intArrayOf(R.id.w_e1, R.id.w_e2, R.id.w_e3)
    private val NP = intArrayOf(R.id.w_p1, R.id.w_p2, R.id.w_p3)
    private val NC = intArrayOf(R.id.w_c1, R.id.w_c2, R.id.w_c3)

    private fun buildNext(c: Context, maxH: Int): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_next)
        v.setOnClickPendingIntent(R.id.w_head, open(c, null, null, 9000))
        v.setOnClickPendingIntent(R.id.w_search, open(c, "search", "1", 9001))
        val a = data(c).optJSONArray("next") ?: JSONArray()
        // Filas según el alto del widget (cada fila ~70 dp)
        val fit = if (maxH <= 0) 3 else ((maxH - 56) / 70).coerceIn(1, 3)
        var n = 0
        while (n < a.length() && n < fit) {
            val o = a.getJSONObject(n)
            v.setViewVisibility(NROW[n], View.VISIBLE)
            v.setTextViewText(NT[n], o.optString("t"))
            v.setTextViewText(NE[n], "T${o.optInt("s")} · E${o.optInt("e")}  ·  ${o.optInt("seen")} de ${o.optInt("total")}")
            val tot = o.optInt("total").coerceAtLeast(1)
            v.setProgressBar(NP[n], tot, o.optInt("seen").coerceAtMost(tot), false)
            thumb(c, o.optString("img"))?.let { v.setImageViewBitmap(NIMG[n], it) } ?: v.setImageViewResource(NIMG[n], R.drawable.widget_ph)
            v.setOnClickPendingIntent(NROW[n], open(c, "open", o.optString("k"), 9100 + n))
            v.setOnClickPendingIntent(NC[n], mark(c, o, 9200 + n))
            n++
        }
        for (i in n until NROW.size) v.setViewVisibility(NROW[i], View.GONE)
        v.setViewVisibility(R.id.w_empty, if (n == 0) View.VISIBLE else View.GONE)
        return v
    }

    /* ---------- «Siguiente episodio» ---------- */

    private fun buildOne(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_one)
        val o = data(c).optJSONArray("next")?.optJSONObject(0)
        if (o == null) {
            v.setViewVisibility(R.id.w1_body, View.GONE); v.setViewVisibility(R.id.w1_empty, View.VISIBLE)
            v.setImageViewResource(R.id.w1_img, R.drawable.widget_ph)
            v.setOnClickPendingIntent(R.id.w1_root, open(c, null, null, 9300))
            return v
        }
        v.setViewVisibility(R.id.w1_body, View.VISIBLE); v.setViewVisibility(R.id.w1_empty, View.GONE)
        v.setTextViewText(R.id.w1_t, o.optString("t"))
        v.setTextViewText(R.id.w1_e, "T${o.optInt("s")} · E${o.optInt("e")}")
        val tot = o.optInt("total").coerceAtLeast(1)
        v.setProgressBar(R.id.w1_p, tot, o.optInt("seen").coerceAtMost(tot), false)
        (poster(c, o.optString("img"), "w342"))?.let { v.setImageViewBitmap(R.id.w1_img, it) } ?: v.setImageViewResource(R.id.w1_img, R.drawable.widget_ph)
        v.setOnClickPendingIntent(R.id.w1_root, open(c, "open", o.optString("k"), 9301))
        v.setOnClickPendingIntent(R.id.w1_c, mark(c, o, 9302))
        return v
    }

    /* ---------- «Próximamente» ---------- */

    private val SROW = intArrayOf(R.id.s_row1, R.id.s_row2, R.id.s_row3, R.id.s_row4)
    private val SIMG = intArrayOf(R.id.s_i1, R.id.s_i2, R.id.s_i3, R.id.s_i4)
    private val SD = intArrayOf(R.id.s_d1, R.id.s_d2, R.id.s_d3, R.id.s_d4)
    private val ST = intArrayOf(R.id.s_t1, R.id.s_t2, R.id.s_t3, R.id.s_t4)
    private val SS = intArrayOf(R.id.s_s1, R.id.s_s2, R.id.s_s3, R.id.s_s4)

    private val DIA3 = listOf("dom", "lun", "mar", "mié", "jue", "vie", "sáb")
    private val MES3 = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")
    /** "Hoy", "Mañana", "vie 19 dic" (con el año si no es este) */
    fun when_(iso: String): String {
        val today = Dates.today()
        if (iso == today) return "Hoy"
        if (iso == Dates.plusDays(1)) return "Mañana"
        val c = Dates.parse(iso) ?: return iso
        val y = c.get(Calendar.YEAR)
        return "${DIA3[c.get(Calendar.DAY_OF_WEEK) - 1]} ${c.get(Calendar.DAY_OF_MONTH)} ${MES3[c.get(Calendar.MONTH)]}" +
            if (y.toString() != today.take(4)) " $y" else ""
    }

    private fun buildSoon(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_soon)
        v.setOnClickPendingIntent(R.id.s_head, open(c, null, null, 9400))
        val today = Dates.today()
        val a = data(c).optJSONArray("soon") ?: JSONArray()
        var n = 0; var i = 0
        while (i < a.length() && n < SROW.size) {
            val o = a.getJSONObject(i++)
            if (o.optString("d") < today) continue   // ya pasó (el widget se repinta cada pocas horas)
            v.setViewVisibility(SROW[n], View.VISIBLE)
            val w = when_(o.optString("d"))
            v.setTextViewText(SD[n], w.uppercase())
            v.setTextColor(SD[n], if (w == "Hoy") 0xFFFF453A.toInt() else if (w == "Mañana") 0xFFFF9F0A.toInt() else 0xFFA1A1A6.toInt())
            v.setTextViewText(ST[n], o.optString("t"))
            v.setTextViewText(SS[n], o.optString("sub"))
            thumb(c, o.optString("img"))?.let { v.setImageViewBitmap(SIMG[n], it) } ?: v.setImageViewResource(SIMG[n], R.drawable.widget_ph)
            v.setOnClickPendingIntent(SROW[n], open(c, "open", o.optString("k"), 9500 + n))
            n++
        }
        for (j in n until SROW.size) v.setViewVisibility(SROW[j], View.GONE)
        v.setViewVisibility(R.id.s_empty, if (n == 0) View.VISIBLE else View.GONE)
        return v
    }
}

/** Widget «A continuación» (mantiene el nombre del widget antiguo para no perder los que ya estén puestos) */
class NextWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { val r = goAsync(); Widgets.refresh(c) { r.finish() } }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle?) { val r = goAsync(); Widgets.refresh(c) { r.finish() } }
}
/** Widget «Siguiente episodio» */
class OneWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { val r = goAsync(); Widgets.refresh(c) { r.finish() } }
}
/** Widget «Próximamente» (se repinta cada pocas horas para que «Hoy» y «Mañana» estén al día) */
class SoonWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { val r = goAsync(); Widgets.refresh(c) { Widgets.clean(c); r.finish() } }
}

/** ✓ de los widgets: marca el siguiente episodio como visto ahora mismo, sin abrir la app, y lo sube a tu cuenta. */
class WidgetAction : BroadcastReceiver() {
    companion object { const val MARK = "io.github.pablocousep.reelog.WIDGET_MARK" }

    override fun onReceive(c: Context, i: Intent) {
        if (i.action != MARK) return
        val k = i.getStringExtra("k") ?: return
        val s = i.getIntExtra("s", 0); val e = i.getIntExtra("e", 0)
        val res = goAsync()
        val app = c.applicationContext
        Thread({
            try {
                if (!Store.loaded) { Kv.dir = app.filesDir; Store.init(app); Cloud.init() }
                // Los datos se tocan en el hilo principal, como en la app
                val done = CountDownLatch(1); var ok = false
                Handler(Looper.getMainLooper()).post {
                    try {
                        val m = Store.item(k)
                        val n = m?.let { Store.nextEp(it) }
                        if (m != null && n != null && n.s == s && n.e == e) {   // evita marcar dos veces con un doble toque
                            Store.setEp(k, s, e, Dates.nowStamp()); Store.logAct(k, "ep", "T$s·E$e")
                            Store.checkComplete(m)
                            Store.persist(); Bus.bump()
                            if (Store.onSaved != null) Store.onSaved?.invoke() else if (Cloud.logged()) Cloud.mark()
                            ok = true
                        }
                    } finally { done.countDown() }
                }
                done.await(5, TimeUnit.SECONDS)
                Notifier.syncFromStore(app)   // repinta los widgets con el siguiente episodio
                if (ok && Store.onSaved == null && Cloud.logged()) runBlocking { withTimeoutOrNull(7000) { Cloud.sync() } }
            } catch (t: Throwable) { Notifier.error(app, t) }
            finally { res.finish() }
        }, "reelog-widget-mark").start()
    }
}
