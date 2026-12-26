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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import io.github.pablocousep.reelog.data.Net
import io.github.pablocousep.reelog.data.Store
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Avisos del sistema. Cada pocas horas (aunque la app esté cerrada) consulta en TMDB lo que sigues
 * y notifica lo que ha cambiado desde la última vez: episodios nuevos, temporadas anunciadas,
 * fechas de estreno, estrenos y cambios de estado. La primera vez que ve un título solo guarda su estado.
 */
object Notifier {
    const val PREFS = "reelog_notif"
    const val CHANNEL = "novedades"
    const val JOB_ID = 4242
    const val PERIOD = 4L * 60 * 60 * 1000   // cada 4 horas; Android puede retrasarlo para ahorrar batería
    const val PERM = "android.permission.POST_NOTIFICATIONS"
    private const val MAX_ITEMS = 60
    private val MES = arrayOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("enabled", false)

    /** ¿Puede la app mostrar notificaciones? (permiso de Android 13+ y que no estén bloqueadas en Ajustes) */
    fun permitted(c: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(PERM) != PackageManager.PERMISSION_GRANTED) return false
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager?
        return nm == null || nm.areNotificationsEnabled()
    }

    /** Lo que sigues (títulos) y la clave de TMDB, para comprobarlo en segundo plano; y el widget. */
    fun syncFromStore(c: Context) {
        val follow = JSONObject().put("key", Store.apiKey).put("prov", JSONArray(Store.myProv))
            .put("items", JSONArray().apply { Store.natKeys().forEach { k -> put(JSONObject().put("k", k).put("t", Store.item(k)?.title ?: "").put("w", if (k in Store.watchlist) 1 else 0)) } })
        val widget = Store.widgetData().toString()
        val p = prefs(c)
        val wOld = p.getString("widgets", "")
        p.edit().putString("follow", follow.toString()).putString("widgets", widget).apply()
        if (wOld != widget) try { Widgets.refresh(c) } catch (e: Throwable) { error(c, e) }
    }

    /** Programa (o cancela) la comprobación periódica según si están activadas (se eligen en la introducción). */
    fun schedule(c: Context) {
        val js = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler? ?: return
        if (!enabled(c)) { js.cancel(JOB_ID); return }
        if (js.allPendingJobs.any { it.id == JOB_ID && it.intervalMillis == PERIOD }) return   // ya está programada
        val svc = ComponentName(c, CheckService::class.java)
        try {
            // Con conexión y sobreviviendo a reinicios del móvil
            js.schedule(JobInfo.Builder(JOB_ID, svc).setPeriodic(PERIOD).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build())
        } catch (e: Throwable) {
            error(c, e)
            // Plan B: sin condiciones (si no hay red, la comprobación simplemente no hace nada)
            try { js.schedule(JobInfo.Builder(JOB_ID, svc).setPeriodic(PERIOD).build()) } catch (e2: Throwable) { error(c, e2) }
        }
    }

    /** Guarda el último error en vez de cerrar la app. */
    fun error(c: Context, e: Throwable) {
        try { prefs(c).edit().putString("err", e.javaClass.simpleName + ": " + e.message).apply() } catch (_: Throwable) { }
    }

    /** Comprueba lo que sigues y muestra los avisos. Devuelve cuántas notificaciones ha mostrado. */
    @Synchronized
    fun check(c: Context): Int {
        val p = prefs(c)
        if (!p.getBoolean("enabled", false)) return 0
        var shown = 0
        io.github.pablocousep.reelog.data.Kv.dir = c.filesDir
        try {
            val follow = JSONObject(p.getString("follow", "{}")!!)
            val key = follow.optString("key", "")
            val items = follow.optJSONArray("items")
            if (key.isEmpty() || items == null) return 0
            val prov = follow.optJSONArray("prov")   // plataformas que paga el usuario
            val wantProv = prov != null && prov.length() > 0
            val snaps = JSONObject(p.getString("snaps", "{}")!!)
            val next = JSONObject()
            val today = today()
            val canShow = permitted(c)
            for (i in 0 until minOf(items.length(), MAX_ITEMS)) {
                val it = items.optJSONObject(i) ?: continue
                val k = it.optString("k", "")
                if (!k.matches(Regex("[mt]\\d+"))) continue
                val tv = k[0] == 't'
                val old = snaps.optJSONObject(k)
                val pend = wantProv && it.optInt("w", 0) == 1
                val d = try {
                    val path = (if (tv) "/tv/" else "/movie/") + k.substring(1)
                    try { io.github.pablocousep.reelog.data.Search.get("api", mapOf("path" to path) + (if (pend) mapOf("append_to_response" to "watch/providers") else emptyMap())) as JSONObject }
                    catch (e: Exception) { get("https://api.themoviedb.org/3$path?language=es-ES" + (if (pend) "&append_to_response=watch/providers" else ""), key) }
                } catch (e: Exception) {
                    if (old != null) next.put(k, old)   // sin red o error puntual: se conserva lo que había
                    continue
                }
                val name = d.optString(if (tv) "name" else "title", it.optString("t", "LogEmAll"))
                val msgs = mutableListOf<String>()
                val sn = if (tv) diffTv(d, old, msgs) else diffMovie(d, old, today, msgs)
                if (pend) diffProv(d, old, sn, prov!!, msgs)
                next.put(k, sn)
                if (msgs.isNotEmpty() && canShow) { show(c, k, name, msgs.joinToString("\n"), d.optString("poster_path", "")); shown++ }
            }
            p.edit().putString("snaps", next.toString()).putLong("last", System.currentTimeMillis()).apply()
        } catch (e: Throwable) { error(c, e) }
        return shown
    }

    private fun diffTv(d: JSONObject, old: JSONObject?, msgs: MutableList<String>): JSONObject {
        val sn = JSONObject()
        val la = d.optJSONObject("last_episode_to_air"); val ne = d.optJSONObject("next_episode_to_air")
        val st = d.optString("status", ""); val ns = d.optInt("number_of_seasons", 0)
        sn.put("st", st); sn.put("ns", ns)
        if (la != null) { sn.put("ls", la.optInt("season_number")); sn.put("le", la.optInt("episode_number")) }
        if (ne != null) { sn.put("xs", ne.optInt("season_number")); sn.put("xe", ne.optInt("episode_number")); sn.put("xd", ne.optString("air_date", "")) }
        if (old == null) return sn
        // Episodio nuevo emitido
        if (la != null && sn.optInt("ls") * 1000 + sn.optInt("le") > old.optInt("ls") * 1000 + old.optInt("le")) {
            val ep = la.optString("name", "")
            msgs.add("Nuevo episodio: T${sn.optInt("ls")} · E${sn.optInt("le")}" + (if (ep.isEmpty() || ep.startsWith("Episodio")) "" else " «$ep»") + " ya disponible")
        }
        // Temporada nueva anunciada
        if (ns > old.optInt("ns") && old.optInt("ns") > 0) msgs.add("Anunciada la temporada $ns")
        // Fecha de estreno de temporada (primer episodio) nueva o cambiada
        if (ne != null && sn.optInt("xe") == 1 && sn.optString("xd").isNotEmpty() && !(sn.optInt("xs") == old.optInt("xs") && sn.optString("xd") == old.optString("xd")))
            msgs.add("La temporada ${sn.optInt("xs")} se estrena el ${fecha(sn.optString("xd"))}")
        // Cambios de estado
        val ost = old.optString("st", "")
        if (st != ost && ost.isNotEmpty()) {
            when {
                st == "Returning Series" && (ost == "Ended" || ost == "Canceled") -> msgs.add("¡Renovada!")
                st == "Ended" -> msgs.add("La serie ha terminado")
                st == "Canceled" -> msgs.add("La serie ha sido cancelada")
            }
        }
        return sn
    }

    private fun diffMovie(d: JSONObject, old: JSONObject?, today: String, msgs: MutableList<String>): JSONObject {
        val sn = JSONObject()
        val st = d.optString("status", ""); val rd = d.optString("release_date", "")
        sn.put("st", st); sn.put("rd", rd)
        val released = st == "Released" || (rd.isNotEmpty() && rd <= today)
        if (old == null) { sn.put("rel", released); return sn }
        var rel = old.optBoolean("rel", false)
        if (!rel && released) { msgs.add(if (rd == today) "Se estrena hoy" else "¡Ya se ha estrenado!"); rel = true }
        else if (!rel && rd.isNotEmpty() && rd > today && rd != old.optString("rd"))
            msgs.add(if (old.optString("rd").isEmpty()) "Ya tiene fecha de estreno: ${fecha(rd)}" else "Nueva fecha de estreno: ${fecha(rd)}")
        if (st == "Canceled" && old.optString("st") != "Canceled") msgs.add("La película ha sido cancelada")
        sn.put("rel", rel)
        return sn
    }

    /** Algo pendiente ha llegado a una de las plataformas del usuario (incluido en la suscripción, gratis o con anuncios). */
    private fun diffProv(d: JSONObject, old: JSONObject?, sn: JSONObject, prov: JSONArray, msgs: MutableList<String>) {
        val es = d.optJSONObject("watch/providers")?.optJSONObject("results")?.optJSONObject("ES")
        val now = JSONArray(); val names = LinkedHashMap<Int, String>()
        if (es != null) for (t in arrayOf("flatrate", "free", "ads")) {
            val a = es.optJSONArray(t) ?: continue
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                if (names.containsKey(o.optInt("provider_id"))) continue
                names[o.optInt("provider_id")] = o.optString("provider_name", ""); now.put(o.optInt("provider_id"))
            }
        }
        sn.put("pv", now)
        val before = old?.optJSONArray("pv") ?: return   // primera vez: solo se apunta cómo está
        val had = (0 until before.length()).map { before.optInt(it) }.toSet()
        for (i in 0 until prov.length()) { val id = prov.optInt(i); if (names.containsKey(id) && id !in had) msgs.add("Ya está en ${names[id]}") }
    }

    /** Notificación de ejemplo para comprobar que todo funciona. */
    fun test(c: Context) {
        try { show(c, "test", "LogEmAll", "Así te avisaremos de los episodios nuevos, temporadas anunciadas y estrenos de lo que sigues.", "") } catch (e: Throwable) { error(c, e) }
    }

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        try {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager? ?: return
            if (nm.getNotificationChannel(CHANNEL) != null) return
            val ch = NotificationChannel(CHANNEL, "Novedades de lo que sigues", NotificationManager.IMPORTANCE_DEFAULT)
            ch.description = "Episodios nuevos, temporadas anunciadas, fechas de estreno y estrenos"
            nm.createNotificationChannel(ch)
        } catch (e: Throwable) { error(c, e) }
    }

    @Suppress("DEPRECATION")
    private fun show(c: Context, k: String, title: String, text: String, posterPath: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager? ?: return
        channel(c)
        val open = Intent(c, AppActivity::class.java).setAction("reelog.OPEN.$k").putExtra("open", k)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(c, k.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CHANNEL) else Notification.Builder(c)
        b.setSmallIcon(R.drawable.ic_stat_logo).setContentTitle(title).setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text)).setColor(0xFFFF5147.toInt())
            .setAutoCancel(true).setContentIntent(pi).setShowWhen(true).setWhen(System.currentTimeMillis())
        if (Build.VERSION.SDK_INT < 26) b.setDefaults(Notification.DEFAULT_ALL)
        if (posterPath.isNotEmpty()) bitmap("https://image.tmdb.org/t/p/w185$posterPath")?.let { b.setLargeIcon(it) }
        nm.notify(k.hashCode(), b.build())
    }

    private fun get(url0: String, key: String): JSONObject {
        val bearer = key.length > 60
        val url = if (bearer) url0 else url0 + (if (url0.contains("?")) "&" else "?") + "api_key=" + URLEncoder.encode(key, "UTF-8")
        val rq = Request.Builder().url(url).header("Accept", "application/json")
        if (bearer) rq.header("Authorization", "Bearer $key")
        Net.http.newCall(rq.build()).execute().use { r ->
            if (r.code != 200) throw java.io.IOException("HTTP ${r.code}")
            return JSONObject(r.body!!.string())
        }
    }

    private fun bitmap(url: String): Bitmap? = try {
        Net.http.newCall(Request.Builder().url(url).build()).execute().use { r -> r.body?.byteStream()?.use { BitmapFactory.decodeStream(it) } }
    } catch (e: Exception) { null }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /** "2026-12-12" → "12 dic" (con el año si no es el actual). */
    fun fecha(iso: String): String = try {
        val p = iso.split("-")
        val s = "${p[2].toInt()} ${MES[p[1].toInt() - 1]}"
        if (p[0] == today().substring(0, 4)) s else "$s de ${p[0]}"
    } catch (e: Exception) { iso }
}
