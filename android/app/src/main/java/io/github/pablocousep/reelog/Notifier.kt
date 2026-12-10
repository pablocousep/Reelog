package io.github.pablocousep.reelog

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Avisos de episodios, temporadas y estrenos, ejecutados por JobScheduler. */
object Notifier {
    data class NewsItem(
        val id: String,
        val mediaKey: String,
        val title: String,
        val message: String,
        val posterPath: String,
        val createdAt: Long,
        val read: Boolean
    )

    const val PREFS = "reelog_notif"
    const val CHANNEL = "novedades"
    const val JOB_ID = 4242
    const val PERIOD = 4L * 60 * 60 * 1000
    private const val MAX_ITEMS = 60
    private const val MAX_NEWS = 100
    private const val NEWS_KEY = "news"
    private val months = arrayOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
    private val accountGeneration = NotificationGeneration()
    private val notificationLock = Any()

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(context: Context): Boolean = prefs(context).getBoolean("enabled", false)

    fun permitted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return manager.areNotificationsEnabled()
    }

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (!enabled(context)) { scheduler.cancel(JOB_ID); return }
        if (scheduler.allPendingJobs.any { it.id == JOB_ID && it.intervalMillis == PERIOD }) return
        val component = ComponentName(context, CheckService::class.java)
        val primary = JobInfo.Builder(JOB_ID, component).setPeriodic(PERIOD)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build()
        try { scheduler.schedule(primary) } catch (failure: Throwable) {
            error(context, failure)
            try { scheduler.schedule(JobInfo.Builder(JOB_ID, component).setPeriodic(PERIOD).build()) }
            catch (fallback: Throwable) { error(context, fallback) }
        }
    }

    /** Stop a scheduled check when JobScheduler revokes its execution window. */
    fun cancelCurrentCheck() {
        accountGeneration.invalidate()
    }

    /** Remove account-specific notification state before sign-out/account switching. */
    fun clearAccountData(context: Context) {
        synchronized(notificationLock) {
            accountGeneration.invalidate()
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            manager?.cancelAll()
        }
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
        scheduler?.cancel(JOB_ID)
        prefs(context).edit()
            .putBoolean("enabled", false)
            .remove("follow")
            .remove("snaps")
            .remove("widget")
            .remove("last")
            .remove("err")
            .remove(NEWS_KEY)
            .apply()
        NextWidget.refresh(context)
    }

    fun error(context: Context, throwable: Throwable) {
        runCatching { prefs(context).edit().putString("err", "${throwable.javaClass.simpleName}: ${throwable.message}").apply() }
    }

    /** Runs the same novelty scan as the scheduled job, respecting its cooldown. */
    fun checkIfDue(
        context: Context,
        force: Boolean = false,
        allowWhenDisabled: Boolean = false
    ): Int {
        val p = prefs(context)
        if (!allowWhenDisabled && !p.getBoolean("enabled", false)) return 0
        val last = p.getLong("last", 0L)
        if (!force && System.currentTimeMillis() - last < PERIOD) return 0
        return check(context, allowWhenDisabled)
    }

    /** In-app novelty history, newest first. */
    fun news(context: Context): List<NewsItem> = synchronized(notificationLock) {
        val rows = runCatching {
            JSONArray(prefs(context).getString(NEWS_KEY, "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val id = row.optString("id")
                val mediaKey = row.optString("k")
                if (id.isBlank() || !mediaKey.matches(Regex("[mt]\\d+"))) continue
                add(
                    NewsItem(
                        id = id,
                        mediaKey = mediaKey,
                        title = row.optString("title").ifBlank { "Reelog" },
                        message = row.optString("message"),
                        posterPath = row.optString("poster"),
                        createdAt = row.optLong("createdAt"),
                        read = row.optBoolean("read", false)
                    )
                )
            }
        }.sortedByDescending { it.createdAt }
    }

    fun markNewsRead(context: Context, id: String? = null) {
        synchronized(notificationLock) {
            val p = prefs(context)
            val rows = runCatching {
                JSONArray(p.getString(NEWS_KEY, "[]") ?: "[]")
            }.getOrDefault(JSONArray())
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                if (id == null || row.optString("id") == id) row.put("read", true)
            }
            p.edit().putString(NEWS_KEY, rows.toString()).apply()
        }
    }

    private fun recordNews(
        context: Context,
        mediaKey: String,
        title: String,
        message: String,
        posterPath: String
    ) {
        val p = prefs(context)
        val rows = runCatching {
            JSONArray(p.getString(NEWS_KEY, "[]") ?: "[]")
        }.getOrDefault(JSONArray())
        val createdAt = System.currentTimeMillis()
        rows.put(
            JSONObject()
                .put("id", "$mediaKey:$createdAt:${message.hashCode()}")
                .put("k", mediaKey)
                .put("title", title)
                .put("message", message)
                .put("poster", posterPath)
                .put("createdAt", createdAt)
                .put("read", false)
        )
        val trimmed = JSONArray()
        val start = (rows.length() - MAX_NEWS).coerceAtLeast(0)
        for (index in start until rows.length()) {
            rows.optJSONObject(index)?.let(trimmed::put)
        }
        p.edit().putString(NEWS_KEY, trimmed.toString()).apply()
    }

    @Synchronized fun check(context: Context, allowWhenDisabled: Boolean = false): Int {
        val p = prefs(context)
        val runGeneration = accountGeneration.snapshot()
        if (!allowWhenDisabled && !p.getBoolean("enabled", false)) return 0
        return try {
            val follow = JSONObject(p.getString("follow", "{}") ?: "{}")
            val apiKey = follow.optString("key")
            val items = follow.optJSONArray("items") ?: return 0
            if (apiKey.isBlank()) return 0
            val providers = follow.optJSONArray("prov") ?: JSONArray()
            val snapshots = JSONObject(p.getString("snaps", "{}") ?: "{}")
            val next = JSONObject()
            var shown = 0
            for (i in 0 until minOf(items.length(), MAX_ITEMS)) {
                if (!accountGeneration.isCurrent(runGeneration) || (!allowWhenDisabled && !p.getBoolean("enabled", false))) return 0
                val entry = items.optJSONObject(i) ?: continue
                val key = entry.optString("k")
                if (!key.matches(Regex("[mt]\\d+"))) continue
                val tv = key.startsWith("t")
                val old = snapshots.optJSONObject(key)
                val includeProviders = providers.length() > 0 && entry.optInt("w") == 1
                val path = if (tv) "tv" else "movie"
                val url = "https://api.themoviedb.org/3/$path/${key.drop(1)}?language=es-ES&api_key=${enc(apiKey)}" +
                    if (includeProviders) "&append_to_response=watch/providers" else ""
                val details = try { get(url) } catch (_: Exception) { if (old != null) next.put(key, old); continue }
                val title = details.optString(if (tv) "name" else "title", entry.optString("t", "Reelog"))
                if (!accountGeneration.isCurrent(runGeneration) || (!allowWhenDisabled && !p.getBoolean("enabled", false))) return 0
                val messages = mutableListOf<String>()
                val snapshot = if (tv) diffSeries(details, old, messages) else diffMovie(details, old, messages)
                if (includeProviders) diffProviders(details, old, snapshot, providers, messages)
                next.put(key, snapshot)
                if (messages.isNotEmpty()) {
                    val message = messages.joinToString("\n")
                    val saved = synchronized(notificationLock) {
                        if (accountGeneration.isCurrent(runGeneration) && (allowWhenDisabled || p.getBoolean("enabled", false))) {
                            recordNews(
                                context, key, title, message,
                                details.optString("poster_path")
                            )
                            if (p.getBoolean("enabled", false) && permitted(context)) {
                                notify(context, key, title, message, details.optString("poster_path"))
                                true
                            } else false
                        } else false
                    }
                    if (saved) shown++
                }
            }
            if (!accountGeneration.isCurrent(runGeneration) || (!allowWhenDisabled && !p.getBoolean("enabled", false))) return 0
            p.edit().putString("snaps", next.toString()).putLong("last", System.currentTimeMillis()).apply()
            shown
        } catch (failure: Throwable) {
            if (accountGeneration.isCurrent(runGeneration)) error(context, failure)
            0
        }
    }

    private fun diffSeries(details: JSONObject, old: JSONObject?, messages: MutableList<String>): JSONObject {
        val last = details.optJSONObject("last_episode_to_air")
        val upcoming = details.optJSONObject("next_episode_to_air")
        val seasonCount = details.optInt("number_of_seasons")
        val snapshot = JSONObject().put("st", details.optString("status")).put("ns", seasonCount)
        if (last != null) snapshot.put("ls", last.optInt("season_number")).put("le", last.optInt("episode_number"))
        if (upcoming != null) snapshot.put("xs", upcoming.optInt("season_number")).put("xe", upcoming.optInt("episode_number")).put("xd", upcoming.optString("air_date"))
        if (old == null) {
            if (upcoming != null && upcoming.optString("air_date").isNotBlank()) {
                val date = upcoming.optString("air_date")
                messages.add(
                    if (date == today()) "Hoy se emite T${upcoming.optInt("season_number")} · E${upcoming.optInt("episode_number")}"
                    else "T${upcoming.optInt("season_number")} · E${upcoming.optInt("episode_number")} se emitirá el ${fecha(date)}"
                )
            }
            return snapshot
        }
        if (last != null && snapshot.optInt("ls") * 1000 + snapshot.optInt("le") > old.optInt("ls") * 1000 + old.optInt("le")) {
            messages.add("Nuevo episodio: T${snapshot.optInt("ls")} · E${snapshot.optInt("le")} ya disponible")
        }
        if (seasonCount > old.optInt("ns") && old.optInt("ns") > 0) messages.add("Anunciada la temporada $seasonCount")
        if (upcoming != null && snapshot.optInt("xe") == 1 && snapshot.optString("xd").isNotBlank() &&
            !(snapshot.optInt("xs") == old.optInt("xs") && snapshot.optString("xd") == old.optString("xd"))) {
            messages.add("La temporada ${snapshot.optInt("xs")} se estrena el ${fecha(snapshot.optString("xd"))}")
        }
        val status = details.optString("status")
        val previous = old.optString("st")
        if (status != previous && previous.isNotBlank()) {
            when (status) { "Returning Series" -> if (previous == "Ended" || previous == "Canceled") messages.add("¡Renovada!")
                "Ended" -> messages.add("La serie ha terminado"); "Canceled" -> messages.add("La serie ha sido cancelada") }
        }
        return snapshot
    }

    private fun diffMovie(details: JSONObject, old: JSONObject?, messages: MutableList<String>): JSONObject {
        val status = details.optString("status")
        val release = details.optString("release_date")
        val today = today()
        val released = status == "Released" || (release.isNotBlank() && release <= today)
        val snapshot = JSONObject().put("st", status).put("rd", release)
        if (old == null) {
            if (release.isNotBlank() && release > today) {
                messages.add("Se estrenará el ${fecha(release)}")
            }
            return snapshot.put("rel", released)
        }
        val wasReleased = old.optBoolean("rel")
        if (!wasReleased && released) messages.add(if (release == today) "Se estrena hoy" else "¡Ya se ha estrenado!")
        else if (!wasReleased && release.isNotBlank() && release > today && release != old.optString("rd"))
            messages.add(if (old.optString("rd").isBlank()) "Ya tiene fecha de estreno: ${fecha(release)}" else "Nueva fecha de estreno: ${fecha(release)}")
        if (status == "Canceled" && old.optString("st") != "Canceled") messages.add("La película ha sido cancelada")
        return snapshot.put("rel", wasReleased || released)
    }

    private fun diffProviders(details: JSONObject, old: JSONObject?, snapshot: JSONObject, subscribed: JSONArray, messages: MutableList<String>) {
        val es = details.optJSONObject("watch/providers")?.optJSONObject("results")?.optJSONObject("ES")
        val now = JSONArray()
        val names = LinkedHashMap<Int, String>()
        listOf("flatrate", "free", "ads").forEach { type ->
            val array = es?.optJSONArray(type) ?: return@forEach
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val id = item.optInt("provider_id")
                if (!names.containsKey(id)) { names[id] = item.optString("provider_name"); now.put(id) }
            }
        }
        snapshot.put("pv", now)
        val before = old?.optJSONArray("pv") ?: return
        val previous = (0 until before.length()).map { before.optInt(it) }.toSet()
        for (i in 0 until subscribed.length()) {
            val id = subscribed.optInt(i)
            if (names.containsKey(id) && id !in previous) messages.add("Ya está en ${names[id]}")
        }
    }

    fun test(context: Context) {
        runCatching { notify(context, "test", "Reelog", "Así te avisaremos de episodios nuevos, temporadas y estrenos.", "") }
            .onFailure { error(context, it) }
    }

    fun channel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL) != null) return
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Novedades de lo que sigues", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Episodios nuevos, temporadas anunciadas, fechas de estreno y estrenos"
            })
        }.onFailure { error(context, it) }
    }

    private fun notify(context: Context, key: String, title: String, message: String, poster: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        channel(context)
        val open = Intent(context, ReelogActivity::class.java).apply {
            action = "reelog.OPEN.$key"
            putExtra("open", key)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(context, key.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, CHANNEL) else Notification.Builder(context)
        builder.setSmallIcon(R.drawable.ic_stat_reelog).setContentTitle(title).setContentText(message)
            .setStyle(Notification.BigTextStyle().bigText(message)).setColor(0xFF3B82F6.toInt())
            .setAutoCancel(true).setContentIntent(pending).setShowWhen(true).setWhen(System.currentTimeMillis())
        if (Build.VERSION.SDK_INT < 26) builder.setDefaults(Notification.DEFAULT_ALL)
        manager.notify(key.hashCode(), builder.build())
    }

    private fun get(url: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000; readTimeout = 20000; setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) kotlin.error("TMDB HTTP $status")
            return JSONObject(body)
        } finally { connection.disconnect() }
    }

    private fun enc(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name())
    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun fecha(iso: String): String = try {
        val parts = iso.split("-")
        val year = parts[0]
        val day = parts[2].toInt()
        val month = months[parts[1].toInt() - 1]
        val short = "$day $month"
        if (year == today().take(4)) short else "$short de $year"
    } catch (_: Exception) { iso }
}
