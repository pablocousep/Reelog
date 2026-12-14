package io.github.pablocousep.reelog

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import org.json.JSONArray

/** Widget de la pantalla de inicio: el siguiente episodio de las series que estás viendo y un botón de búsqueda. */
class NextWidget : AppWidgetProvider() {

    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        ids.forEach { m.updateAppWidget(it, build(c)) }
    }

    companion object {
        private val ROWS = intArrayOf(R.id.w_row1, R.id.w_row2, R.id.w_row3)
        private val TITLES = intArrayOf(R.id.w_t1, R.id.w_t2, R.id.w_t3)
        private val EPS = intArrayOf(R.id.w_e1, R.id.w_e2, R.id.w_e3)

        /** Lo llama la app cuando cambian tus series. */
        fun refresh(c: Context) {
            val m = AppWidgetManager.getInstance(c)
            m.getAppWidgetIds(ComponentName(c, NextWidget::class.java))?.forEach { m.updateAppWidget(it, build(c)) }
        }

        private fun open(c: Context, extra: String?, value: String?, code: Int): PendingIntent {
            val i = Intent(c, MainActivity::class.java)
                .setAction("io.github.pablocousep.reelog.WIDGET_$code")   // cada botón con su propio intent
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (extra != null) i.putExtra(extra, value)
            return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        fun build(c: Context): RemoteViews {
            val v = RemoteViews(c.packageName, R.layout.widget_next)
            v.setOnClickPendingIntent(R.id.w_head, open(c, null, null, 9000))
            v.setOnClickPendingIntent(R.id.w_search, open(c, "search", "1", 9001))
            var n = 0
            try {
                val a = JSONArray(Notifier.prefs(c).getString("widget", "[]"))
                var i = 0
                while (i < a.length() && n < ROWS.size) {
                    val o = a.getJSONObject(i++)
                    val k = o.optString("k", "")
                    if (k.isEmpty()) continue
                    v.setTextViewText(TITLES[n], o.optString("t", ""))
                    v.setTextViewText(EPS[n], o.optString("e", ""))
                    v.setViewVisibility(ROWS[n], View.VISIBLE)
                    v.setOnClickPendingIntent(ROWS[n], open(c, "open", k, 9100 + n))
                    n++
                }
            } catch (_: Exception) { }
            for (i in n until ROWS.size) v.setViewVisibility(ROWS[i], View.GONE)
            v.setViewVisibility(R.id.w_empty, if (n == 0) View.VISIBLE else View.GONE)
            return v
        }
    }
}
