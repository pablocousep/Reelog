package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class NewsItem(val id: String, val k: String, val text: String, val whenD: String, val t: Long, var read: Boolean)

/** Novedades de lo que sigues (se comprueban al abrir la app). Mismo almacenamiento que la web (reelog_news). */
object News {
    private const val FILE = "reelog_news.json"
    private var snap = JSONObject(); private var col = JSONObject(); private var last = 0L
    /** Próximo episodio según la última comprobación (para los widgets): s, e, fecha */
    fun nextAirOf(k: String): Triple<Int, Int, String>? = snap.optJSONObject(k)?.optJSONArray("ne")?.let { a ->
        a.optString(2).takeIf { it.isNotEmpty() }?.let { Triple(a.optInt(0), a.optInt(1), it) } }
    /** Fecha de estreno de una película según la última comprobación */
    fun releaseOf(k: String): String = snap.optJSONObject(k)?.optString("rd").orEmpty()
    val items = mutableListOf<NewsItem>()
    val fresh = mutableSetOf<String>()   // estaban sin leer al abrir la pestaña: siguen resaltadas en esta sesión
    @Volatile private var busy = false
    private val ST_TV = mapOf("Returning Series" to "en emisión", "Ended" to "finalizada", "Canceled" to "cancelada", "In Production" to "en producción", "Planned" to "anunciada")

    fun init() {
        val o = Kv.obj(FILE)
        snap = o.optJSONObject("snap") ?: JSONObject(); col = o.optJSONObject("col") ?: JSONObject(); last = o.optLong("last")
        items.clear()
        o.optJSONArray("items").objects().forEach { items.add(NewsItem(it.str("id"), it.str("k"), it.str("text"), it.str("when"), it.optLong("t"), it.optBoolean("read"))) }
    }
    fun save() {
        val o = JSONObject().put("snap", snap).put("col", col).put("last", last)
            .put("items", JSONArray().apply { items.forEach { put(JSONObject().put("id", it.id).put("k", it.k).put("text", it.text).put("when", it.whenD).put("t", it.t).put("read", it.read)) } })
        Kv.write(FILE, o.toString())
    }
    fun unread() = items.count { !it.read }
    fun isNew(x: NewsItem) = !x.read || x.id in fresh
    fun markRead() { var ch = false; items.forEach { if (!it.read) { fresh.add(it.id); it.read = true; ch = true } }; if (ch) { save(); Bus.bump() } }

    private fun push(k: String, id: String, text: String, whenD: String): Boolean {
        synchronized(items) {
            if (items.any { it.id == id }) return false
            items.add(0, NewsItem(id, k, text, whenD, System.currentTimeMillis(), false))
            while (items.size > 80) items.removeAt(items.size - 1)
        }
        return true
    }

    /** Tipo de novedad: (clase, etiqueta) */
    fun kind(x: NewsItem): Pair<String, String> {
        val sub = x.id.substringAfter(":")
        return when {
            x.id.startsWith("col:") -> "saga" to "Saga"
            Regex("^pv\\d").containsMatchIn(sub) -> "avail" to "En tu plataforma"
            Regex("^ep\\d").containsMatchIn(sub) -> "ep" to "Nuevo episodio"
            sub.startsWith("today") -> "today" to "Se emite hoy"
            Regex("^ne\\d").containsMatchIn(sub) -> "soon" to "Próximo episodio"
            Regex("^s\\d").containsMatchIn(sub) -> "season" to "Nueva temporada"
            sub.startsWith("rd") -> "soon" to "Estreno"
            sub == "rel" -> "ep" to "Ya disponible"
            sub == "cancel" -> "off" to "Cancelada"
            else -> "info" to "Novedad"
        }
    }

    suspend fun check(force: Boolean = false): Int {
        if (Tmdb.mode != "live" || busy) return 0
        if (!force && System.currentTimeMillis() - last < 3 * 3600e3) return 0
        busy = true; last = System.currentTimeMillis()
        var added = 0
        try {
            val keys = Store.followedKeys().sortedBy { snap.optJSONObject(it)?.optLong("c") ?: 0 }.take(40)
            val queue = ArrayDeque(keys)
            coroutineScope {
                (0 until 4).map {
                    async {
                        while (true) {
                            val k = synchronized(queue) { queue.removeFirstOrNull() } ?: break
                            try { val n = checkOne(k); synchronized(queue) { added += n } } catch (e: Exception) { }
                        }
                    }
                }.awaitAll()
            }
            save(); Platforms.flush()
        } finally { busy = false }
        Bus.bump()
        return added
    }

    private suspend fun checkOne(k: String): Int {
        val tv = k[0] == 't'; val old = snap.optJSONObject(k); val m = Store.item(k); val today = Dates.today()
        val d = Tmdb.api("/${if (tv) "tv" else "movie"}/${k.drop(1)}", mapOf("append_to_response" to "watch/providers"))
        val pvp = d.optJSONObject("watch/providers")?.optJSONObject("results")?.optJSONObject(Tmdb.REGION)
        Platforms.setPV(k, pvp)
        val name = d.str("name").ifEmpty { d.str("title") }.ifEmpty { m?.title ?: "" }
        if (m != null && d.has("original_language")) { m.anime = Tmdb.isAnime(d); Store.remember(k) }
        var n = 0
        val add = { sub: String, text: String, w: String -> if (old != null && push(k, "$k:$sub", text, w)) n++ }
        val info = { sub: String, text: String, w: String -> if (push(k, "$k:$sub", text, w)) n++ }
        val sn: JSONObject
        if (tv) {
            val la = d.optJSONObject("last_episode_to_air"); val ne = d.optJSONObject("next_episode_to_air")
            sn = JSONObject().put("c", System.currentTimeMillis()).put("st", d.str("status")).put("ns", d.optInt("number_of_seasons"))
            val sla = la?.let { JSONArray().put(it.optInt("season_number")).put(it.optInt("episode_number")).put(it.str("air_date")) }
            val sne = ne?.let { JSONArray().put(it.optInt("season_number")).put(it.optInt("episode_number")).put(it.str("air_date")) }
            sn.put("la", sla ?: JSONObject.NULL); sn.put("ne", sne ?: JSONObject.NULL)
            val ola = old?.optJSONArray("la")
            if (sla != null && old != null && (ola == null || sla.optInt(0) > ola.optInt(0) || (sla.optInt(0) == ola.optInt(0) && sla.optInt(1) > ola.optInt(1)))) {
                val nm = la?.str("name").orEmpty()
                add("ep${sla.optInt(0)}x${sla.optInt(1)}", "Nuevo episodio de $name: T${sla.optInt(0)} · E${sla.optInt(1)}${if (nm.isNotEmpty()) " «$nm»" else ""} ya disponible", sla.optString(2))
            }
            if (old != null && sn.optInt("ns") > old.optInt("ns")) add("s${sn.optInt("ns")}", "$name tendrá temporada ${sn.optInt("ns")}", "")
            if (sne != null && sne.optString(2).isNotEmpty()) {
                val (s, e, dt) = Triple(sne.optInt(0), sne.optInt(1), sne.optString(2))
                if (dt == today) info("today${s}x$e", "Hoy se emite el T$s · E$e de $name", today)
                else info("ne${s}x$e@$dt", "$name: el T$s · E$e se emitirá el ${Dates.short(dt)}", dt)
            }
            val st = sn.str("st")
            if (old != null && st != old.str("st") && ST_TV[st] != null) add("st$st", "$name ahora está ${ST_TV[st]}", "")
            if (m != null && m.full) {
                la?.let { m.lastAired = SE(it.optInt("season_number"), it.optInt("episode_number")) }
                m.nextAir = ne?.takeIf { it.str("air_date").isNotEmpty() }?.let { NextAir(it.optInt("season_number"), it.optInt("episode_number"), it.str("air_date"), it.str("name")) }
            }
        } else {
            val rd = d.str("release_date"); val cid = d.optJSONObject("belongs_to_collection")?.optInt("id")
            sn = JSONObject().put("c", System.currentTimeMillis()).put("st", d.str("status")).put("rd", rd).put("col", cid ?: JSONObject.NULL)
            if (rd.isNotEmpty() && rd > today && (old == null || rd != old.str("rd"))) info("rd$rd", "$name se estrenará el ${Dates.short(rd)}", rd)
            if (old != null && sn.str("st") == "Released" && old.str("st").isNotEmpty() && old.str("st") != "Released") add("rel", "$name ya se ha estrenado", rd)
            if (old != null && sn.str("st") == "Canceled" && old.str("st") != "Canceled") add("cancel", "$name ha sido cancelada", "")
        }
        // Algo de tus pendientes ha llegado a una de tus plataformas
        val now = Platforms.ids(pvp); val names = Platforms.names(pvp)
        sn.put("pv", jarr(now))
        val opv = old?.optJSONArray("pv")
        if (opv != null && k in Store.watchlist) {
            val had = (0 until opv.length()).map { opv.optInt(it) }
            now.filter { it in Store.myProv && it !in had }.forEach { add("pv$it", "$name ya está en ${names[it]}", today) }
        }
        synchronized(snap) { snap.put(k, sn) }
        if (!tv) (sn.opt("col") as? Int)?.let { n += checkSaga(it, k, name) }
        return n
    }

    /** Secuelas: si una película que sigues pertenece a una saga, avisa de las entregas nuevas o próximas */
    private suspend fun checkSaga(cid: Int, k: String, name: String): Int {
        val prev = synchronized(col) { col.optJSONObject(cid.toString()) }
        if (prev != null && System.currentTimeMillis() - prev.optLong("c") < 24 * 3600e3) return 0
        val d = Tmdb.api("/collection/$cid"); val parts = d.optJSONArray("parts").objects(); var n = 0; val today = Dates.today()
        val had = prev?.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.optInt(it) } }
        parts.forEach { p ->
            val pk = "m" + p.optInt("id"); if (pk == k) return@forEach
            val rd = p.str("release_date")
            val isNew = had != null && p.optInt("id") !in had; val up = rd.isEmpty() || rd > today
            if (!isNew && !up) return@forEach
            Tmdb.mapT(p, "movie")?.let { Store.remember(pk) }
            val w = if (rd.isNotEmpty()) (if (rd > today) "estreno el ${Dates.short(rd)}" else Dates.short(rd)) else "sin fecha"
            if (push(pk, "col:${p.optInt("id")}", "${if (isNew) "Nueva película" else "Próximamente"} en la saga ${d.str("name").ifEmpty { name }}: ${p.str("title")} ($w)", rd)) n++
        }
        synchronized(col) { col.put(cid.toString(), JSONObject().put("c", System.currentTimeMillis()).put("ids", jarr(parts.map { it.optInt("id") }))) }
        return n
    }
}

/** Check-in «Viendo ahora»: cuenta atrás y hora a la que acaba (reelog_now en la web) */
data class Chk(val k: String, val s: Int, val e: Int, val dur: Int, val t0: Long, val pause: Long, val pacc: Long, val title: String, val name: String, val poster: String?, val told: Boolean)

object Checkin {
    private const val FILE = "reelog_now.json"
    var cur: Chk? = null; private set

    fun init() {
        cur = Kv.read(FILE)?.let {
            try { val o = JSONObject(it); Chk(o.str("k"), o.optInt("s"), o.optInt("e"), o.optInt("dur"), o.optLong("t0"), o.optLong("pause"), o.optLong("pacc"), o.str("title"), o.str("name"), o.strOrNull("poster"), o.optInt("told") == 1) } catch (e: Exception) { null }
        }?.takeIf { it.k.isNotEmpty() && it.dur > 0 }
    }
    private fun persist() {
        val c = cur
        Kv.write(FILE, c?.let { JSONObject().put("k", it.k).put("s", it.s).put("e", it.e).put("dur", it.dur).put("t0", it.t0).put("pause", it.pause).put("pacc", it.pacc).put("title", it.title).put("name", it.name).put("poster", it.poster ?: JSONObject.NULL).put("told", if (it.told) 1 else 0).toString() })
        Bus.bump()
    }
    fun elapsed(): Long = cur?.let { maxOf(0, (if (it.pause > 0) it.pause else System.currentTimeMillis()) - it.t0 - it.pacc) } ?: 0
    fun start(c: Chk) { cur = c; persist() }
    fun end() { cur = null; persist() }
    fun togglePause() {
        val c = cur ?: return
        cur = if (c.pause > 0) c.copy(pacc = c.pacc + System.currentTimeMillis() - c.pause, pause = 0) else c.copy(pause = System.currentTimeMillis())
        persist()
    }
    fun told() { cur = cur?.copy(told = true); persist() }
}
