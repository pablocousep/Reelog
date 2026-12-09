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
import org.json.JSONObject

/** Widget: muestra los próximos episodios de las series seguidas. */
class NextWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context)) }
    }

    companion object {
        private val ROWS = intArrayOf(R.id.w_row1, R.id.w_row2, R.id.w_row3)
        private val TITLES = intArrayOf(R.id.w_t1, R.id.w_t2, R.id.w_t3)
        private val EPS = intArrayOf(R.id.w_e1, R.id.w_e2, R.id.w_e3)

        @JvmStatic fun refreshFromLibrary(context: Context, data: JSONObject) {
            val keys = LinkedHashSet<String>()
            listOf("watchlist", "watched").forEach { field ->
                val array = data.optJSONArray(field) ?: JSONArray()
                for (i in 0 until array.length()) {
                    val key = array.optString(i)
                    if (key.startsWith("t")) keys.add(key)
                }
            }
            val eps = data.optJSONObject("eps")
            eps?.keys()?.forEach { if (it.startsWith("t")) keys.add(it) }
            val items = data.optJSONObject("items") ?: JSONObject()
            val output = JSONArray()
            keys.take(3).forEach { key ->
                val item = items.optJSONObject(key) ?: return@forEach
                val progress = eps?.optJSONObject(key)
                var maxSeason = 0
                var maxEpisode = 0
                progress?.keys()?.forEach { episodeKey ->
                    val parts = episodeKey.split("x")
                    val season = parts.getOrNull(0)?.toIntOrNull() ?: 0
                    val episode = parts.getOrNull(1)?.toIntOrNull() ?: 0
                    if (season * 1000 + episode > maxSeason * 1000 + maxEpisode) { maxSeason = season; maxEpisode = episode }
                }
                val next = if (maxSeason > 0) "Siguiente: T$maxSeason · E${maxEpisode + 1}" else "Empieza a verla"
                output.put(JSONObject().put("k", key).put("t", item.optString("title")).put("e", next))
            }
            Notifier.prefs(context).edit().putString("widget", output.toString()).apply()
            refresh(context)
        }
        @JvmStatic fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, NextWidget::class.java))
                .forEach { manager.updateAppWidget(it, build(context)) }
        }

        private fun open(context: Context, extra: String?, value: String?, code: Int): PendingIntent {
            val intent = Intent(context, ReelogActivity::class.java).apply {
                action = "io.github.pablocousep.reelog.WIDGET_$code"
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                if (extra != null && value != null) putExtra(extra, value)
            }
            return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }

        @JvmStatic fun build(context: Context): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_next)
            views.setOnClickPendingIntent(R.id.w_head, open(context, null, null, 9000))
            views.setOnClickPendingIntent(R.id.w_search, open(context, "search", "1", 9001))
            var count = 0
            try {
                val items = JSONArray(Notifier.prefs(context).getString("widget", "[]"))
                for (i in 0 until minOf(items.length(), ROWS.size)) {
                    val item: JSONObject = items.getJSONObject(i)
                    val key = item.optString("k")
                    if (key.isBlank()) continue
                    views.setTextViewText(TITLES[count], item.optString("t"))
                    views.setTextViewText(EPS[count], item.optString("e"))
                    views.setViewVisibility(ROWS[count], View.VISIBLE)
                    views.setOnClickPendingIntent(ROWS[count], open(context, "open", key, 9100 + count))
                    count++
                }
            } catch (_: Exception) { }
            for (i in count until ROWS.size) views.setViewVisibility(ROWS[i], View.GONE)
            views.setViewVisibility(R.id.w_empty, if (count == 0) View.VISIBLE else View.GONE)
            return views
        }
    }
}
