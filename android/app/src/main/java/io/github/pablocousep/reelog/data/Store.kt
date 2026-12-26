package io.github.pablocousep.reelog.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Archivos pequeños en filesDir (equivalen a las claves de localStorage de la web) */
object Kv {
    lateinit var dir: File
    fun read(name: String): String? = try { File(dir, name).takeIf { it.exists() }?.readText() } catch (e: Exception) { null }
    fun write(name: String, text: String?) {
        try {
            val f = File(dir, name)
            if (text == null) { f.delete(); return }
            val tmp = File(dir, "$name.tmp")
            tmp.writeText(text); tmp.renameTo(f)
        } catch (e: Exception) { }
    }
    fun obj(name: String): JSONObject = try { read(name)?.let { JSONObject(it) } ?: JSONObject() } catch (e: Exception) { JSONObject() }
}

/**
 * La biblioteca del usuario (S en la web). Se guarda con el mismo formato JSON que la web para que la
 * sincronización con la nube y las copias exportadas sean compatibles entre las dos versiones.
 */
object Store {
    const val FILE = "reelog_v3.json"
    const val DEFAULT_KEY = "0661f2726abec723e64f2433c5da3c22"
    val SYNC_FIELDS = listOf("watchlist", "watched", "watchedAt", "favorites", "lists", "ratings", "activity", "items", "eps", "epv", "prefs", "home", "photo", "diary", "games")

    /** Catálogo en memoria: todas las fichas conocidas (CACHE de la web) */
    val cache = ConcurrentHashMap<String, Title>()

    val watchlist = mutableListOf<String>()
    val watched = mutableListOf<String>()
    val favorites = mutableListOf<String>()
    val ratings = mutableMapOf<String, Int>()
    val watchedAt = mutableMapOf<String, String>()
    val activity = mutableListOf<Act>()
    val remembered = linkedSetOf<String>()                       // claves de S.items
    val eps = mutableMapOf<String, MutableMap<String, String>>()   // "1x3" -> fecha ("" = visto sin fecha)
    val epv = mutableMapOf<String, MutableMap<String, EpVote>>()
    val lists = mutableListOf<UList>()
    val diary = mutableListOf<Diary>()
    /** Estado de los videojuegos que no cabe en pendientes/vistos: {g123: {st: playing|dropped, p: "PS5"}} */
    val games = mutableMapOf<String, JSONObject>()
    var home = mutableListOf<HomeBlock>()
    var photo: String? = null
    var apiKey = DEFAULT_KEY
    var spoil = true
    var epPoll = true
    var myProv = mutableListOf<Int>()
    var myGPlat = mutableListOf<String>()      // Mis plataformas de juego (ids de GPlat)
    var gpSkip = false                         // «Ahora no» al aviso de elegir plataformas
    var prefsExtra = JSONObject()
    var onboarded = false
    var notifAsked = false
    private var extraTop = JSONObject()   // claves de S que esta versión no conoce

    var onSaved: (() -> Unit)? = null    // la nube y el widget se enteran de cada cambio

    @Volatile var loaded = false   // los widgets pueden despertar la app sin abrirla
    fun init(ctx: Context) {
        Kv.dir = ctx.filesDir; loaded = true
        load(Kv.read(FILE)?.let { try { JSONObject(it) } catch (e: Exception) { null } } ?: JSONObject())
    }
    fun hasLocalFile() = Kv.read(FILE) != null

    /* ---------------- Carga y guardado ---------------- */

    fun load(o: JSONObject) {
        watchlist.clear(); watchlist.addAll(o.optJSONArray("watchlist").strings())
        watched.clear(); watched.addAll(o.optJSONArray("watched").strings())
        favorites.clear(); favorites.addAll(o.optJSONArray("favorites").strings())
        ratings.clear(); o.optJSONObject("ratings")?.let { r -> r.keys().forEach { k -> r.optInt(k).takeIf { it > 0 }?.let { ratings[k] = it } } }
        watchedAt.clear(); o.optJSONObject("watchedAt")?.let { r -> r.keys().forEach { k -> r.strOrNull(k)?.let { watchedAt[k] = it } } }
        activity.clear(); o.optJSONArray("activity").objects().forEach { activity.add(Act(it.str("k"), it.str("verb"), it.str("x"), it.optLong("t"))) }
        remembered.clear()
        o.optJSONObject("items")?.let { its ->
            its.keys().forEach { k ->
                val j = its.optJSONObject(k) ?: return@forEach
                val t = cache.getOrPut(k) { Title(k) }
                if (!t.full) t.absorb(j) else if (t.title.isEmpty()) t.absorb(j)
                remembered.add(k)
            }
        }
        eps.clear()
        o.optJSONObject("eps")?.let { e ->
            e.keys().forEach { k ->
                val m = e.optJSONObject(k) ?: return@forEach
                val mm = mutableMapOf<String, String>()
                m.keys().forEach { x -> val v = m.opt(x); if (v is String) mm[x] = v else if (v == true) mm[x] = "" }
                if (mm.isNotEmpty()) eps[k] = mm
            }
        }
        epv.clear()
        o.optJSONObject("epv")?.let { e ->
            e.keys().forEach { k ->
                val m = e.optJSONObject(k) ?: return@forEach
                val mm = mutableMapOf<String, EpVote>()
                m.keys().forEach { x -> m.optJSONObject(x)?.let { mm[x] = EpVote(it.optInt("r"), it.str("mvp")) } }
                epv[k] = mm
            }
        }
        lists.clear(); o.optJSONArray("lists").objects().forEach { lists.add(UList.from(it)) }
        games.clear(); o.optJSONObject("games")?.let { g -> g.keys().forEach { k -> g.optJSONObject(k)?.let { games[k] = it } } }
        diary.clear(); o.optJSONArray("diary")?.objects()?.forEach { if (it.str("k").isNotEmpty() && it.str("id").isNotEmpty()) diary.add(Diary.from(it)) }
        home = homeOrder(o.optJSONArray("home"))
        photo = o.strOrNull("photo")
        apiKey = o.str("apiKey").ifEmpty { DEFAULT_KEY }
        val p = o.optJSONObject("prefs") ?: JSONObject()
        spoil = p.optBoolean("spoil", true); epPoll = p.optBoolean("epPoll", true)
        myProv = (0 until (p.optJSONArray("myProv")?.length() ?: 0)).map { p.optJSONArray("myProv")!!.optInt(it) }.filter { it > 0 }.toMutableList()
        myGPlat = p.optJSONArray("myGPlat").strings().filter { GPlat.BY.containsKey(it) }.toMutableList()
        gpSkip = p.optInt("gpSkip") == 1 || p.optBoolean("gpSkip")
        prefsExtra = JSONObject(p.toString()).apply { remove("spoil"); remove("epPoll"); remove("myProv"); remove("myGPlat"); remove("gpSkip") }
        onboarded = o.optBoolean("onboarded", false); notifAsked = o.optBoolean("notifAsked", false)
        extraTop = JSONObject(o.toString()).apply {
            (SYNC_FIELDS + listOf("apiKey", "onboarded", "notifAsked", "collection", "demo", "whenPref")).forEach { remove(it) }
        }
        // Colección antigua -> lista «Colección»
        o.optJSONArray("collection").strings().takeIf { it.isNotEmpty() }?.let { col ->
            val l = lists.find { it.name == "Colección" }
            if (l != null) col.forEach { if (it !in l.items) l.items.add(it) }
            else lists.add(UList("l" + java.lang.Long.toString(System.currentTimeMillis(), 36), "Colección", col, JSONObject(), false, null, JSONObject()))
        }
        normalize()
    }

    private fun normalize() {
        watched.filter { it.startsWith("g") && cache[it]?.endless == true }.forEach { unfinish(it) }   // los juegos sin final no se terminan
        watchlist.removeAll { it in watched }   // o la has visto o la vas a ver
        // Diario: lo visto sin entrada recibe una (id fijo: si dos dispositivos la crean, se funden en una)
        val have = diary.map { it.k }.toSet()
        watched.forEach { k -> if (k !in have) diary.add(Diary("v-$k", k, watchedAt[k] ?: "", ratings[k] ?: 0, "", JSONObject())) }
    }

    fun homeOrder(a: JSONArray?): MutableList<HomeBlock> {
        val out = mutableListOf<HomeBlock>(); val seen = mutableSetOf<String>()
        a.objects().forEach { b -> val id = b.str("id"); if (HOME_BLOCKS.any { it.first == id } && seen.add(id)) out.add(HomeBlock(id, b.optBoolean("on", true))) }
        HOME_BLOCKS.forEachIndexed { i, (id, _) -> if (id !in seen) out.add(minOf(out.size, i), HomeBlock(id, true)) }
        return out
    }

    fun toJson(): JSONObject {
        val o = JSONObject(extraTop.toString())
        o.put("watchlist", jarr(watchlist)); o.put("watched", jarr(watched)); o.put("favorites", jarr(favorites))
        o.put("ratings", JSONObject().apply { ratings.forEach { (k, v) -> put(k, v) } })
        o.put("watchedAt", JSONObject().apply { watchedAt.forEach { (k, v) -> put(k, v) } })
        o.put("activity", jarr(activity.map { it.json() }))
        o.put("items", JSONObject().apply { remembered.forEach { k -> cache[k]?.let { put(k, it.slim()) } } })
        o.put("eps", JSONObject().apply { eps.forEach { (k, m) -> put(k, JSONObject().apply { m.forEach { (x, v) -> put(x, if (v.isEmpty()) true else v) } }) } })
        o.put("epv", JSONObject().apply { epv.forEach { (k, m) -> put(k, JSONObject().apply { m.forEach { (x, v) -> put(x, JSONObject().put("r", v.r).put("mvp", v.mvp)) } }) } })
        o.put("lists", jarr(lists.map { it.json() }))
        o.put("diary", jarr(diary.map { it.json() }))
        o.put("games", JSONObject().apply { games.forEach { (k, v) -> put(k, v) } })
        o.put("home", jarr(home.map { JSONObject().put("id", it.id).put("on", it.on) }))
        photo?.let { o.put("photo", it) }
        o.put("apiKey", apiKey)
        o.put("prefs", JSONObject(prefsExtra.toString()).put("spoil", spoil).put("epPoll", epPoll).put("myProv", jarr(myProv)).apply {
            if (myGPlat.isNotEmpty()) put("myGPlat", jarr(myGPlat)); if (gpSkip) put("gpSkip", 1)
        })
        if (onboarded) o.put("onboarded", true)
        if (notifAsked) o.put("notifAsked", true)
        return o
    }

    /** Los campos que se sincronizan con la nube */
    fun snapshot(): JSONObject {
        val all = toJson(); val d = JSONObject()
        SYNC_FIELDS.forEach { f -> if (all.has(f)) d.put(f, all.get(f)) }
        return JSONObject(d.toString())
    }

    /** Aplica lo que llega de la nube. Devuelve true si algo ha cambiado */
    fun applyDoc(d: JSONObject, quiet: Boolean = true): Boolean {
        val before = snapshot()
        val all = toJson()
        SYNC_FIELDS.forEach { f -> if (d.has(f)) all.put(f, deepCopy(d.get(f))) else if (f == "photo") all.remove("photo") }
        load(all)
        persist()
        val changed = !jeq(before, snapshot())
        if (changed) Bus.bump()
        if (!quiet) onSaved?.invoke()
        return changed
    }

    fun persist() { Kv.write(FILE, toJson().toString()) }

    /** save() de la web: guarda, repinta y avisa a la nube y al widget */
    fun save() { persist(); Bus.bump(); onSaved?.invoke() }

    /* ---------------- Consultas ---------------- */

    fun item(k: String?): Title? = k?.let { cache[it] }
    fun remember(k: String) { if (cache[k] != null) remembered.add(k) }

    fun epsOf(k: String): Map<String, String> = eps[k] ?: emptyMap()
    fun watchedCount(k: String) = eps[k]?.size ?: 0
    fun airedCount(m: Title): Int {
        val ss = m.seasons ?: return 0
        val la = m.lastAired ?: return m.epTotal
        return ss.filter { it.n < la.s }.sumOf { it.count } + la.e
    }
    fun nextEp(m: Title): SE? {
        val ss = m.seasons ?: return null
        val e = epsOf(m.key); val l = m.lastAired
        for (s in ss) for (i in 1..s.count) {
            if (l != null && (s.n > l.s || (s.n == l.s && i > l.e))) return null
            if (!e.containsKey("${s.n}x$i")) return SE(s.n, i)
        }
        return null
    }
    fun followed(): List<Title> = (watchlist + eps.keys.filter { watchedCount(it) > 0 }).distinct().mapNotNull { item(it) }.filter { it.isSerie }
    fun latestEp(k: String): String? = epsOf(k).values.filter { it.isNotEmpty() }.maxOrNull()
    fun followedKeys(): List<String> = (watchlist + watched + eps.keys + favorites + lists.flatMap { it.items }).distinct().filter { Regex("^[mt]\\d+$").matches(it) }
    fun inList(k: String) = lists.count { k in it.items }
    fun diaryOf(k: String) = diary.filter { it.k == k }.sortedByDescending { it.d }

    /* ---------------- Cambios ---------------- */

    fun logAct(k: String, verb: String, x: String = "") {
        activity.add(0, Act(k, verb, x, System.currentTimeMillis()))
        while (activity.size > 50) activity.removeAt(activity.size - 1)
    }
    private fun toggle(a: MutableList<String>, k: String): Boolean { if (a.remove(k)) return false; a.add(k); return true }

    fun setEp(k: String, s: Int, e: Int, v: String?) {
        val m = eps.getOrPut(k) { mutableMapOf() }
        if (v != null) m["${s}x$e"] = v else m.remove("${s}x$e")
        if (m.isEmpty()) eps.remove(k)
        remember(k)
    }

    /** La serie pasa a vistas cuando están todos sus episodios */
    fun checkComplete(m: Title): Boolean {
        if (m.epTotal > 0 && watchedCount(m.key) >= m.epTotal && m.key !in watched) {
            watched.add(m.key); watchedAt[m.key] = latestEp(m.key) ?: Dates.nowStamp(); watchlist.remove(m.key)
            logAct(m.key, "watched")
            if (diaryOf(m.key).isEmpty()) diaryAdd(m.key, watchedAt[m.key] ?: Dates.nowStamp())
            return true
        }
        return false
    }

    fun addPending(k: String): Pair<Boolean, String> {
        val a = toggle(watchlist, k); var moved = false
        if (a) { logAct(k, "added"); games.remove(k); if (watched.remove(k)) { watchedAt.remove(k); moved = true } }
        remember(k)
        if (k.startsWith("g")) return a to (if (a) "Añadido a pendientes" else "Quitado de pendientes")
        if (Books.isKey(k)) return a to (if (a) "Añadido a Quiero leer" else "Quitado de Quiero leer")
        return a to (if (a) (if (moved) "Movida de vistas a pendientes" else "Añadida a pendientes") else "Quitada de pendientes")
    }

    fun setWatched(k: String, stamp: String): String {
        if (Checkin.cur?.k == k) Checkin.end()
        if (k !in watched) watched.add(k)
        watchedAt[k] = stamp
        val moved = watchlist.remove(k)
        logAct(k, "watched"); remember(k)
        if (diaryOf(k).isEmpty()) diaryAdd(k, stamp, ratings[k] ?: 0)
        return if (moved) "Movida de pendientes a vistas" else "Marcada como vista"
    }
    fun unwatch(k: String): String {
        watched.remove(k); watchedAt.remove(k); diary.removeAll { it.k == k }
        return "Desmarcada como vista"
    }
    fun toggleFav(k: String): String { val a = toggle(favorites, k); if (a) logAct(k, "fav"); remember(k); return if (a) "Añadida a favoritos" else "Quitada de favoritos" }

    fun rate(k: String, n: Int): String {
        if (ratings[k] == n) ratings.remove(k) else ratings[k] = n
        if (ratings[k] != null) {
            if (k !in watched && gameState(k) != "playing" && gameState(k) != "dropped") { watched.add(k); watchedAt.putIfAbsent(k, Dates.nowStamp()); watchlist.remove(k); if (diaryOf(k).isEmpty()) diaryAdd(k, watchedAt[k]!!, n) }
            logAct(k, "rated")
        }
        remember(k)
        return ratings[k]?.let { "Puntuación: $it de 5" } ?: "Puntuación eliminada"
    }

    private fun dyId() = "v" + java.lang.Long.toString(System.currentTimeMillis(), 36) + java.lang.Long.toString((Math.random() * 1.7e6).toLong(), 36)
    fun diaryAdd(k: String, d: String, r: Int = 0) { diary.add(Diary(if (diaryOf(k).isNotEmpty()) dyId() else "v-$k", k, d, r, "", JSONObject())) }

    /** Sección de una lista: la guarda al crearla; las antiguas son de cine salvo que solo tengan juegos */
    fun listSec(l: UList): String = l.extra.optString("sec").takeIf { it in Sec.ALL }.orEmpty().ifEmpty { if (l.items.isNotEmpty() && l.items.all { it.startsWith("g") }) Sec.GAMES else Sec.CINE }
    /** Las series que sigues de una sección (Cine y series o Anime) */
    fun followedIn(sec: String): List<Title> = followed().filter { Sec.of(it.key) == sec }
    fun newList(name: String, add: String?, sec: String = Sec.of(add)): UList {
        val l = UList("l" + java.lang.Long.toString(System.currentTimeMillis(), 36), name.take(60), mutableListOf(), JSONObject(), false, null, JSONObject().apply { if (sec != Sec.CINE) put("sec", sec) })
        if (add != null) { l.items.add(add); remember(add); logAct(add, "list", l.name) }
        lists.add(l); return l
    }
    fun togglePick(l: UList, k: String): Boolean { val on = toggle(l.items, k); if (on) { remember(k); logAct(k, "list", l.name) }; return on }

    /* ---------------- Videojuegos ---------------- */

    /** pending | playing | done | dropped | "" */
    fun gameState(k: String): String = when {
        k in watched -> "done"
        k in watchlist -> "pending"
        else -> games[k]?.optString("st").orEmpty()
    }
    fun gamePlat(k: String): String = games[k]?.optString("p").orEmpty()
    /** Juegos sin final (Valorant, Fortnite…): no se terminan; se tienen pendientes, se juegan o se dejan */
    fun gameEnd(m: Title?): Boolean = m?.endless == true
    /** Un juego sin final que quedó como terminado (de antes de saberlo) pasa a «Jugando» */
    fun unfinish(k: String) {
        if (!watched.remove(k)) return
        watchedAt.remove(k); diary.removeAll { it.k == k }
        games[k] = JSONObject((games[k] ?: JSONObject()).toString()).put("st", "playing")
        activity.replaceAll { if (it.k == k && it.verb == "watched") it.copy(verb = "playing") else it }
    }
    fun setGamePlat(k: String, p: String) { games.getOrPut(k) { JSONObject() }.let { if (p.isEmpty()) it.remove("p") else it.put("p", p) }; if (games[k]?.length() == 0) games.remove(k) }

    /** Cambia el estado de un juego (el mismo estado otra vez lo quita). Devuelve el aviso */
    fun setGameState(k: String, st: String, stamp: String = Dates.nowStamp()): String {
        val cur = gameState(k); val to = if (cur == st) "" else st
        val p = gamePlat(k); val m = item(k); val pg = games[k]?.optInt("pg") ?: 0
        watchlist.remove(k)
        if (to != "done" && k in watched) { watched.remove(k); watchedAt.remove(k); diary.removeAll { it.k == k } }
        games.remove(k)
        when (to) {
            "pending" -> { watchlist.add(k); logAct(k, "added") }
            "playing" -> { games[k] = JSONObject().put("st", "playing"); logAct(k, "playing") }
            "dropped" -> { games[k] = JSONObject().put("st", "dropped"); logAct(k, "dropped") }
            "done" -> { if (k !in watched) watched.add(k); watchedAt[k] = stamp; logAct(k, "watched"); if (diaryOf(k).isEmpty()) diaryAdd(k, stamp, ratings[k] ?: 0) }
        }
        if (pg > 0 && (to == "playing" || to == "dropped")) games[k]?.put("pg", pg)   // el libro que dejas guarda por dónde ibas
        if (p.isNotEmpty() && to.isNotEmpty()) setGamePlat(k, p)
        if (to == "playing" && p.isEmpty() && m != null) m.platforms.filter { GPlat.mine(m, it) }.singleOrNull()?.let { setGamePlat(k, it) }   // si solo puedes jugarlo en un sitio, queda elegido
        remember(k)
        if (Books.isKey(k)) return when (to) { "pending" -> "Añadido a Quiero leer"; "playing" -> "Leyendo"; "done" -> "Marcado como leído"; "dropped" -> "Marcado como abandonado"; else -> "Quitado de tu biblioteca" }
        return when (to) { "pending" -> "Añadido a pendientes"; "playing" -> "Jugando"; "done" -> "Marcado como terminado"; "dropped" -> "Marcado como abandonado"; else -> "Quitado de tu biblioteca" }
    }
    /** Juegos o libros con ese estado */
    private fun stIn(st: String, f: (String) -> Boolean): List<Title> = when (st) {
        "pending" -> watchlist.toList()
        "done" -> watched.toList()
        else -> games.filter { it.value.optString("st") == st }.keys.toList()
    }.filter(f).mapNotNull { item(it) }
    fun gamesIn(st: String) = stIn(st) { it.startsWith("g") }
    fun booksIn(st: String) = stIn(st) { Books.isKey(it) }

    fun saveVote(k: String, s: Int, e: Int, r: Int, mvp: String) {
        if (r == 0 && mvp.isEmpty()) return
        epv.getOrPut(k) { mutableMapOf() }["${s}x$e"] = EpVote(r, mvp)
    }

    /* ---------------- Copia de seguridad (mismo formato que la web) ---------------- */

    fun exportText(): String {
        val all = toJson(); val d = JSONObject()
        listOf("watchlist", "watched", "watchedAt", "favorites", "lists", "ratings", "activity", "items", "eps", "epv", "prefs", "home", "diary", "games").forEach { d.put(it, all.opt(it)) }
        return JSONObject().put("app", "reelog").put("version", 5).put("exported", isoUtc()).put("data", d).toString()
    }

    /** Importa una copia: reemplaza los datos. Devuelve un error legible o null si ha ido bien */
    fun importText(text: String): String? {
        val o = try { JSONObject(text) } catch (e: Exception) { return "Eso no es una copia válida (JSON incorrecto)." }
        val app = o.str("app")
        val d = o.optJSONObject("data")
        if ((app != "reelog" && app != "cinevault") || d == null) return "El archivo no es una copia de LogEmAll."
        val strs = { f: String -> d.optJSONArray(f)?.let { a -> (0 until a.length()).all { a.opt(it) is String } } == true }
        if (!listOf("watchlist", "watched", "favorites").all(strs) || d.optJSONObject("ratings") == null || d.optJSONObject("items") == null)
            return "El archivo no es una copia de LogEmAll."
        val all = toJson()
        listOf("watchlist", "watched", "favorites", "ratings", "items", "activity", "eps", "watchedAt", "lists", "epv", "diary", "prefs", "home", "collection", "games").forEach { f ->
            if (d.has(f)) all.put(f, d.get(f)) else if (f in listOf("activity", "eps", "watchedAt", "lists", "epv", "diary", "games")) all.remove(f)
        }
        load(all); save()
        return null
    }

    /* ---------------- Widget y notificaciones ---------------- */

    /** Datos de los widgets: lo que estás viendo (siguiente episodio) y lo que se estrena pronto */
    fun widgetData(): org.json.JSONObject {
        val next = org.json.JSONArray()
        followed().filter { it.seasons != null && nextEp(it) != null && watchedCount(it.key) > 0 }
            .sortedByDescending { latestEp(it.key) ?: "" }.take(4).forEach { m ->
                val n = nextEp(m)!!
                next.put(org.json.JSONObject().put("k", m.key).put("t", m.title).put("s", n.s).put("e", n.e)
                    .put("seen", watchedCount(m.key)).put("total", airedCount(m).coerceAtLeast(watchedCount(m.key)))
                    .put("img", m.poster ?: "").put("bd", m.backdrop ?: ""))
            }
        val today = Dates.today()
        val soon = mutableListOf<org.json.JSONObject>()
        followed().forEach { m ->
            // La ficha (si está cargada) o la última comprobación de novedades
            val a = m.nextAir ?: News.nextAirOf(m.key)?.let { (s, e, d) -> NextAir(s, e, d, "") } ?: return@forEach
            if (a.date >= today) soon += org.json.JSONObject().put("k", m.key).put("t", m.title).put("d", a.date)
                .put("sub", "T${a.s} · E${a.e}" + if (a.name.isNotEmpty() && !a.name.startsWith("Episodio")) " · ${a.name}" else "").put("img", m.poster ?: "")
        }
        (watchlist + lists.flatMap { it.items }).distinct().mapNotNull { item(it) }.filter { it.type == "película" && it.key !in watched }.forEach { m ->
            val d = News.releaseOf(m.key).ifEmpty { m.date }
            if (d >= today) soon += org.json.JSONObject().put("k", m.key).put("t", m.title).put("d", d).put("sub", "Estreno de la película").put("img", m.poster ?: "")
        }
        return org.json.JSONObject().put("next", next).put("soon", org.json.JSONArray(soon.sortedBy { it.optString("d") }.take(5)))
    }

    /** Lo que vigilan las notificaciones: primero series en curso y lo pendiente; de lo visto, solo series */
    fun natKeys(): List<String> = (eps.keys + watchlist + favorites + lists.flatMap { it.items } + watched.filter { it.startsWith("t") })
        .distinct().filter { Regex("^[mt]\\d+$").matches(it) }.take(60)
}
