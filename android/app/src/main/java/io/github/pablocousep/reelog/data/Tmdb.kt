package io.github.pablocousep.reelog.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class Provider(val id: Int, val name: String, val logo: String?)

/** Catálogo de TMDB (themoviedb.org). Mismas consultas que la web. */
object Tmdb {
    const val API = "https://api.themoviedb.org/3"
    const val IMG = "https://image.tmdb.org/t/p/"
    const val REGION = "ES"
    private const val BDSIZE = "w780"

    var mode by mutableStateOf("load")         // "load" (conectando) | "live" | "off" (sin conexión)
    var lastErr: Throwable? = null
    var trending by mutableStateOf<List<Title>>(emptyList())
    var movies by mutableStateOf<List<Title>>(emptyList())
    var series by mutableStateOf<List<Title>>(emptyList())
    var upcoming by mutableStateOf<List<Title>>(emptyList())
    var tvUpcoming by mutableStateOf<List<Title>?>(null)
    /** Cine y Anime tienen sus propias listas; trending, movies… son las de la sección abierta */
    class Cat { var trending = emptyList<Title>(); var movies = emptyList<Title>(); var series = emptyList<Title>(); var upcoming = emptyList<Title>(); var tvUpcoming: List<Title>? = null }
    private val cats = mapOf(Sec.CINE to Cat(), Sec.ANIME to Cat())
    var sec = Sec.CINE; private set
    fun useSec(s: String) {
        sec = if (s == Sec.ANIME) Sec.ANIME else Sec.CINE
        val c = cats.getValue(sec)
        trending = c.trending; movies = c.movies; series = c.series; upcoming = c.upcoming; tvUpcoming = c.tvUpcoming
        recs = recCache[sec] ?: emptyList()
    }
    /** Anime: animación (16) japonesa */
    val AQ = mapOf("with_genres" to "16", "with_original_language" to "ja")
    fun isAnime(r: JSONObject): Boolean {
        if (r.str("original_language") != "ja") return false
        r.optJSONArray("genre_ids")?.let { a -> return (0 until a.length()).any { a.optInt(it) == 16 } }
        return r.optJSONArray("genres").objects().any { it.optInt("id") == 16 }
    }
    val latin = Regex("^[\\p{IsLatin}\\d\\s\\p{P}\\p{S}]+$")
    var genresMovie: Map<Int, String> = emptyMap(); var genresTv: Map<Int, String> = emptyMap()
    var mlist: List<Pair<Int, String>> = emptyList(); var tlist: List<Pair<Int, String>> = emptyList()
    var provs by mutableStateOf(listOf(Provider(8, "Netflix", null), Provider(119, "Prime Video", null), Provider(337, "Disney+", null),
        Provider(1899, "HBO Max", null), Provider(149, "Movistar Plus+", null), Provider(350, "Apple TV+", null), Provider(63, "Filmin", null), Provider(1773, "SkyShowtime", null), Provider(CRUNCHY, "Crunchyroll", null)))
    /** Crunchyroll es de anime: en Anime va la primera de los filtros y en Cine y series no sale */
    const val CRUNCHY = 283
    fun provsFor(sec: String): List<Provider> = if (sec == Sec.ANIME) provs.filter { it.id == CRUNCHY } + provs.filter { it.id != CRUNCHY } else provs.filter { it.id != CRUNCHY }
    private var provsFallback = true

    private val seasons = ConcurrentHashMap<String, List<Ep>>()
    private val fullLocks = ConcurrentHashMap<String, Mutex>()

    /** Todo lo de TMDB pasa por nuestro servidor, que lo guarda y lo compara con lo último antes de contestar. Si no responde, se pregunta a TMDB */
    suspend fun api(path: String, params: Map<String, Any> = emptyMap()): JSONObject = Search.api(path, params) { direct(path, params) }
    suspend fun direct(path: String, params: Map<String, Any> = emptyMap()): JSONObject = withContext(Dispatchers.IO) {
        val b = (API + path).toHttpUrl().newBuilder().addQueryParameter("language", (params["language"] ?: "es-ES").toString())
        params.forEach { (k, v) -> if (k != "language") b.addQueryParameter(k, v.toString()) }
        val key = Store.apiKey
        val rq = Request.Builder()
        if (key.length > 60) rq.header("Authorization", "Bearer $key") else b.addQueryParameter("api_key", key)
        Net.http.newCall(rq.url(b.build()).build()).execute().use { r ->
            if (!r.isSuccessful) throw HttpError(r.code, "HTTP ${r.code}")
            JSONObject(r.body!!.string())
        }
    }

    fun mapT(r: JSONObject, forced: String? = null): Title? {
        val mt = r.str("media_type").ifEmpty { forced ?: "" }
        if (mt != "movie" && mt != "tv") return null
        val key = (if (mt == "movie") "m" else "t") + r.optInt("id")
        val date = r.str("release_date").ifEmpty { r.str("first_air_date") }
        val gm = if (mt == "movie") genresMovie else genresTv
        val it = Store.cache.getOrPut(key) { Title(key) }
        it.tmdb = r.optInt("id"); it.mt = mt
        it.title = r.str("title").ifEmpty { r.str("name") }.ifEmpty { "Sin título" }
        it.year = date.take(4).ifEmpty { "—" }
        if (mt == "movie") it.date = date
        it.type = if (mt == "movie") "película" else "serie"
        it.rating = r.optDouble("vote_average", 0.0).let { v -> if (v.isNaN()) 0.0 else v }
        it.poster = r.strOrNull("poster_path")?.let { p -> IMG + "w342" + p }
        it.backdrop = r.strOrNull("backdrop_path")?.let { p -> IMG + BDSIZE + p }
        if (r.has("original_language") && r.has("genre_ids")) it.anime = isAnime(r)
        if (!it.full) {
            val ids = r.optJSONArray("genre_ids")
            it.genres = (0 until (ids?.length() ?: 0)).mapNotNull { i -> gm[ids!!.optInt(i)] }
            it.overview = r.str("overview")
        }
        return it
    }
    fun mapAll(d: JSONObject, f: String? = null): List<Title> = d.optJSONArray("results").objects().mapNotNull { mapT(it, f) }

    /** Ficha de persona (openPerson de la web): datos, biografía (con respaldo en inglés) y sus títulos */
    suspend fun person(id: Int): PersonInfo {
        val d = api("/person/$id", mapOf("append_to_response" to "combined_credits"))
        var bio = d.str("biography")
        if (bio.isEmpty()) bio = runCatching { api("/person/$id", mapOf("language" to "en-US")).str("biography") }.getOrDefault("")
        val cc = d.optJSONObject("combined_credits")
        val seen = HashSet<String>()
        fun pick(l: List<JSONObject>) = l.filter { r ->
            val mt = r.str("media_type")
            (mt == "movie" || mt == "tv") && r.strOrNull("poster_path") != null &&
                !(mt == "tv" && r.optJSONArray("genre_ids").let { a -> (0 until (a?.length() ?: 0)).any { a!!.optInt(it) == 10767 || a.optInt(it) == 10763 } })
        }.filter { seen.add(it.str("media_type") + it.optInt("id")) }
        val cast = pick(cc?.optJSONArray("cast").objects().sortedByDescending { it.optDouble("popularity", 0.0) }).mapNotNull { mapT(it) }
        seen.clear()
        val dir = pick(cc?.optJSONArray("crew").objects().filter { it.str("job") == "Director" || it.str("job") == "Creator" || it.str("department") == "Directing" }).mapNotNull { mapT(it) }
        return PersonInfo(id, d.str("name"), d.strOrNull("profile_path")?.let { IMG + "w185" + it }, d.str("known_for_department"),
            d.strOrNull("birthday"), d.strOrNull("deathday"), d.strOrNull("place_of_birth"), bio, cast.map { it.key }, dir.map { it.key })
    }

    /** Se conecta con el catálogo. Mientras tanto no está «sin conexión», sino «conectando» */
    suspend fun connect(): Boolean {
        if (mode != "live") mode = "load"
        val t = System.currentTimeMillis()
        for (n in 0..1) try { loadRemote(); return true } catch (e: CancellationException) { throw e } catch (e: Exception) {
            // Si ha fallado en el acto, puede que el móvil aún esté cogiendo la red: un segundo intento antes de darla por perdida
            if (n == 1 || System.currentTimeMillis() - t > 3000) { goOff(e); return false }
            delay(1200)
        }
        return false
    }

    /** Espera a que acabe el primer intento de conexión (no usar en segundo plano: ahí nadie conecta) */
    suspend fun connected() { snapshotFlow { mode }.first { it != "load" } }

    suspend fun loadRemote() = coroutineScope {
        val (gm, gt) = listOf(async { api("/genre/movie/list") }, async { api("/genre/tv/list") }).awaitAll()
        mlist = gm.optJSONArray("genres").objects().map { it.optInt("id") to it.str("name") }
        tlist = gt.optJSONArray("genres").objects().map { it.optInt("id") to genreEs(it.str("name")) }
        genresMovie = mlist.toMap(); genresTv = tlist.toMap()
        val r = listOf(async { api("/trending/all/week") }, async { api("/movie/popular") }, async { api("/tv/popular") }, async { api("/movie/upcoming", mapOf("region" to "ES")) }).awaitAll()
        // Anime (si falla, Cine sigue funcionando)
        val soft = { p: String, q: Map<String, Any> -> async { try { api(p, AQ + q) } catch (e: Exception) { JSONObject() } } }
        val today = Dates.today(); val noKids = "without_genres" to "10762"
        val a = listOf(soft("/discover/tv", mapOf(noKids, "air_date.gte" to Dates.plusDays(-10), "air_date.lte" to Dates.plusDays(7), "vote_count.gte" to 20, "sort_by" to "popularity.desc")),
            soft("/discover/tv", mapOf(noKids, "vote_count.gte" to 300, "sort_by" to "popularity.desc")),
            soft("/discover/movie", mapOf("vote_count.gte" to 100, "sort_by" to "popularity.desc")),
            soft("/discover/movie", mapOf("primary_release_date.gte" to today, "sort_by" to "popularity.desc"))).awaitAll()
        val noA = { l: List<Title> -> l.filter { it.poster != null && it.anime != true } }
        val onlyA = { l: List<Title> -> l.filter { it.poster != null && it.anime == true && latin.matches(it.title) } }
        cats.getValue(Sec.CINE).apply { trending = noA(mapAll(r[0])); movies = noA(mapAll(r[1], "movie")); series = noA(mapAll(r[2], "tv")); upcoming = noA(mapAll(r[3], "movie")) }
        // En emisión: primero las de estos años (las que llevan décadas, como Conan, después) y de destacado una con imagen
        val cy = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val air = onlyA(mapAll(a[0], "tv")).sortedByDescending { (it.year.toIntOrNull() ?: 0) >= cy - 10 }.toMutableList()
        air.indexOfFirst { it.backdrop != null }.takeIf { it > 0 }?.let { air.add(0, air.removeAt(it)) }
        cats.getValue(Sec.ANIME).apply { trending = air; series = onlyA(mapAll(a[1], "tv")); movies = onlyA(mapAll(a[2], "movie")); upcoming = onlyA(mapAll(a[3], "movie")) }
        useSec(sec)
        mode = "live"; lastErr = null
    }
    fun goOff(e: Throwable?) { lastErr = e; mode = "off" }

    /** Ficha completa: duración, reparto, tráiler, similares, temporadas, dónde ver */
    suspend fun ensureFull(m: Title): Title {
        if (m.full || m.tmdb == 0 || mode != "live") return m
        val lock = fullLocks.getOrPut(m.key) { Mutex() }
        lock.withLock {
            if (m.full) return m
            try {
                val d = api("/${m.mt}/${m.tmdb}", mapOf("append_to_response" to "credits,videos,similar,external_ids,watch/providers", "include_video_language" to "es,en"))
                m.prov = d.optJSONObject("watch/providers")?.optJSONObject("results")?.optJSONObject(REGION)
                Platforms.setPV(m.key, m.prov)
                m.imdb = d.optJSONObject("external_ids")?.strOrNull("imdb_id") ?: d.strOrNull("imdb_id") ?: m.imdb
                d.optJSONArray("genres").objects().takeIf { it.isNotEmpty() }?.let { g -> m.genres = g.map { genreEs(it.str("name")) } }
                if (d.has("original_language")) m.anime = isAnime(d)
                d.strOrNull("overview")?.let { m.overview = it }
                val credits = d.optJSONObject("credits")
                m.cast = credits?.optJSONArray("cast").objects().take(14).map { Cast(it.optInt("id"), it.str("name"), it.str("character"), it.strOrNull("profile_path")?.let { p -> IMG + "w185" + p }) }
                m.crew = (if (m.mt == "tv") d.optJSONArray("created_by").objects().map { Crew(it.optInt("id"), it.str("name"), "Creación") }
                else credits?.optJSONArray("crew").objects().filter { it.str("job") == "Director" }.map { Crew(it.optInt("id"), it.str("name"), "Dirección") }).take(3)
                val vs = d.optJSONObject("videos")?.optJSONArray("results").objects().filter { it.str("site") == "YouTube" && Regex("^[\\w-]+$").matches(it.str("key")) }
                m.trailer = (vs.find { it.str("type") == "Trailer" && it.str("iso_639_1") == "es" } ?: vs.find { it.str("type") == "Trailer" } ?: vs.find { it.str("type") == "Teaser" })?.str("key")
                m.similar = mapAll(d.optJSONObject("similar") ?: JSONObject(), m.mt).filter { it.poster != null }.take(12).map { it.key }
                if (m.mt == "movie") {
                    val rt = d.optInt("runtime")
                    m.runtime = if (rt > 0) "${rt / 60}h ${rt % 60}m" else ""
                    if (rt > 0) m.rtMin = rt
                    d.strOrNull("release_date")?.let { m.date = it }
                } else {
                    m.seasons = d.optJSONArray("seasons").objects().filter { it.optInt("season_number") > 0 && it.optInt("episode_count") > 0 }
                        .map { Season(it.optInt("season_number"), it.optInt("episode_count")) }
                    m.epTotal = m.seasons!!.sumOf { it.count }
                    d.optJSONArray("episode_run_time")?.let { a -> (0 until a.length()).map { a.optInt(it) }.firstOrNull { it > 0 }?.let { m.epRun = it } }
                    val n = m.seasons!!.size
                    m.runtime = if (n > 0) "$n temporada${if (n > 1) "s" else ""}" else ""
                    val l = d.optJSONObject("last_episode_to_air"); val nx = d.optJSONObject("next_episode_to_air")
                    m.lastAired = l?.let { SE(it.optInt("season_number"), it.optInt("episode_number")) }
                    m.nextAir = nx?.takeIf { it.strOrNull("air_date") != null }?.let { NextAir(it.optInt("season_number"), it.optInt("episode_number"), it.str("air_date"), it.str("name")) }
                }
                m.full = true
                if (m.key in Store.remembered) Store.persist()
                Bus.bump()
            } catch (e: Exception) { android.util.Log.w("LogEmAll", "ensureFull ${m.key}", e) }
        }
        return m
    }

    suspend fun loadSeason(m: Title, n: Int): List<Ep> {
        val id = "${m.key}:$n"
        seasons[id]?.let { return it }
        if (m.tmdb == 0 || mode != "live") return emptyList()
        val d = api("/tv/${m.tmdb}/season/$n")
        val eps = d.optJSONArray("episodes").objects().map {
            val e = it.optInt("episode_number")
            Ep(e, it.str("name").ifEmpty { "Episodio $e" }, it.str("air_date"), it.optInt("runtime"), it.str("overview"), it.strOrNull("still_path")?.let { p -> IMG + "w500" + p })
        }
        seasons[id] = eps
        return eps
    }
    fun seasonCached(m: Title, n: Int) = seasons["${m.key}:$n"]

    suspend fun loadTvUpcoming() {
        val s = sec; val anime = s == Sec.ANIME
        val today = Dates.today()
        val q = mapOf("sort_by" to "popularity.desc", "first_air_date.gte" to today, "first_air_date.lte" to Dates.plusDays(150), "include_null_first_air_dates" to "false") +
            (if (anime) AQ + ("without_genres" to "10762") else emptyMap())
        val ok = setOf("es", "en", "ca", "gl", "eu")
        val ds = coroutineScope { listOf(1, 2).map { p -> async { try { api("/discover/tv", q + ("page" to p)) } catch (e: Exception) { JSONObject() } } }.awaitAll() }
        val seen = mutableSetOf<String>()
        val l = ds.flatMap { it.optJSONArray("results").objects() }.filter { (if (anime) isAnime(it) else it.str("original_language") in ok) && latin.matches(it.str("name")) }
            .mapNotNull { r -> mapT(r, "tv")?.also { it.premiere = r.str("first_air_date") } }
            .filter { it.premiere.isNotEmpty() && it.poster != null && seen.add(it.key) }
        cats.getValue(s).tvUpcoming = l
        if (sec == s) tvUpcoming = l
    }

    /** Lo guardado antes de existir la sección Anime no sabe si es anime: se pregunta a TMDB una vez, y solo por lo que es de animación */
    private var animeScanning = false
    suspend fun animeScan() {
        if (animeScanning || mode != "live") return
        val ks = Store.followedKeys() + Store.diary.map { it.k } + Store.ratings.keys
        val todo = mutableListOf<String>(); var changed = false; var found = 0
        ks.distinct().filter { Regex("^[mt]\\d+$").matches(it) }.forEach { k ->
            val m = Store.item(k) ?: return@forEach
            if (m.anime != null) return@forEach
            if (m.genres.isNotEmpty() && "Animación" !in m.genres) { m.anime = false; Store.remember(k); changed = true } else todo += k
        }
        if (todo.isNotEmpty()) {
            animeScanning = true
            try {
                coroutineScope {
                    val q = java.util.concurrent.ConcurrentLinkedQueue(todo)
                    (1..3).map { async { while (true) { val k = q.poll() ?: break
                        try { val d = api("/${if (k[0] == 'm') "movie" else "tv"}/${k.drop(1)}"); val a = isAnime(d); Store.item(k)?.anime = a; Store.remember(k); if (a) found++; changed = true } catch (e: Exception) { } } } }.awaitAll()
                }
            } finally { animeScanning = false }
        }
        if (changed) { Store.save(); if (found > 0) Bus.bump() }
    }

    /* ---------------- Recomendaciones «Para ti» ---------------- */
    var recs by mutableStateOf<List<Title>>(emptyList())
    private val recCache = ConcurrentHashMap<String, List<Title>>(); private val recSigs = ConcurrentHashMap<String, String>()   // una por sección
    suspend fun loadRecs() {
        if (mode != "live") return
        val s = sec; val anime = s == Sec.ANIME
        val sc = { k: String -> (Store.ratings[k] ?: 0) * 3 + (if (k in Store.favorites) 4 else 0) + (if (k in Store.watched) 1 else 0) + (if (Store.eps[k] != null) 1 else 0) }
        val seeds = (Store.ratings.keys + Store.favorites + Store.watched.takeLast(30) + Store.eps.keys).distinct()
            .filter { Regex("^[mt]\\d+$").matches(it) && Sec.of(it) == s && !((Store.ratings[it] ?: 0) in 1..2) }.sortedByDescending(sc).take(5)
        if (seeds.isEmpty()) { recCache[s] = emptyList(); if (sec == s) recs = emptyList(); return }
        val sig = seeds.joinToString(); if (sig == recSigs[s]) return
        val score = ConcurrentHashMap<String, Double>()
        coroutineScope {
            seeds.mapIndexed { i, k ->
                async {
                    try {
                        val mt = if (k[0] == 'm') "movie" else "tv"
                        mapAll(api("/$mt/${k.drop(1)}/recommendations"), mt).filter { it.poster != null && (it.anime == true) == anime }.forEachIndexed { j, m ->
                            score.merge(m.key, (5 - i) * .5 + maxOf(0, 20 - j) / 20.0 + m.rating / 10) { a, b -> a + b }
                        }
                    } catch (e: Exception) { }
                }
            }.awaitAll()
        }
        val mine = (Store.watched + Store.watchlist + seeds).toSet()
        val l = score.entries.filter { it.key !in mine }.sortedByDescending { it.value }.take(20).mapNotNull { Store.item(it.key) }
        recCache[s] = l; recSigs[s] = sig
        if (sec == s) recs = l
    }

    /* ---------------- Plataformas (JustWatch vía TMDB) ---------------- */
    suspend fun loadProviders() {
        if (!provsFallback || mode != "live") return
        try {
            val d = api("/watch/providers/movie", mapOf("watch_region" to REGION))
            val l = d.optJSONArray("results").objects().filter { it.strOrNull("logo_path") != null }.sortedBy(::prio)
            val want = provs.map { it.id }
            var pick = l.filter { it.optInt("provider_id") in want }
            if (pick.size < 5) pick = l.take(10)
            if (pick.isNotEmpty()) { provs = pick.map { Provider(it.optInt("provider_id"), it.str("provider_name"), IMG + "w92" + it.str("logo_path")) }; provsFallback = false }
        } catch (e: Exception) { }
    }
    private fun prio(p: JSONObject): Int = p.optJSONObject("display_priorities")?.takeIf { it.has(REGION) }?.optInt(REGION) ?: p.optInt("display_priority", 999)
    private var allProv: List<Provider>? = null
    suspend fun loadAllProviders(): List<Provider> {
        allProv?.let { return it }
        val (a, b) = coroutineScope { listOf("movie", "tv").map { t -> async { try { api("/watch/providers/$t", mapOf("watch_region" to REGION)) } catch (e: Exception) { JSONObject() } } }.awaitAll() }
        val m = LinkedHashMap<Int, JSONObject>()
        (a.optJSONArray("results").objects() + b.optJSONArray("results").objects()).forEach { if (it.strOrNull("logo_path") != null) m.putIfAbsent(it.optInt("provider_id"), it) }
        // Crunchyroll, entre las grandes (en España va muy abajo)
        return m.values.sortedBy { if (it.optInt("provider_id") == CRUNCHY) 9 else prio(it) }.take(30).map { Provider(it.optInt("provider_id"), it.str("provider_name"), IMG + "w92" + it.str("logo_path")) }.also { allProv = it }
    }
}

/** Qué hay en «mis plataformas» de cada título (PV en la web) */
object Platforms {
    private const val FILE = "reelog_pv.json"
    private val pv: JSONObject by lazy { Kv.obj(FILE) }
    @Volatile private var dirty = false

    fun setPV(k: String, p: JSONObject?) {
        val ids = org.json.JSONArray(); val n = JSONObject(); val l = JSONObject()
        listOf("flatrate", "free", "ads").forEach { t ->
            p?.optJSONArray(t).objects().forEach {
                val id = it.optInt("provider_id")
                if (!n.has(id.toString())) { ids.put(id); n.put(id.toString(), it.str("provider_name")); l.put(id.toString(), it.str("logo_path")) }
            }
        }
        synchronized(pv) { pv.put(k, JSONObject().put("t", System.currentTimeMillis()).put("ids", ids).put("n", n).put("l", l)) }
        dirty = true
    }
    fun ids(p: JSONObject?): List<Int> {
        val out = mutableListOf<Int>()
        listOf("flatrate", "free", "ads").forEach { t -> p?.optJSONArray(t).objects().forEach { val id = it.optInt("provider_id"); if (id !in out) out.add(id) } }
        return out
    }
    fun names(p: JSONObject?): Map<Int, String> {
        val out = mutableMapOf<Int, String>()
        listOf("flatrate", "free", "ads").forEach { t -> p?.optJSONArray(t).objects().forEach { out.putIfAbsent(it.optInt("provider_id"), it.str("provider_name")) } }
        return out
    }
    fun flush() { if (dirty) { dirty = false; synchronized(pv) { Kv.write(FILE, pv.toString()) } } }

    /** El título está en una de tus plataformas: (nombre, logo) */
    fun onMine(k: String): Pair<String, String?>? {
        val mine = Store.myProv; if (mine.isEmpty()) return null
        val e = synchronized(pv) { pv.optJSONObject(k) } ?: return null
        val ids = e.optJSONArray("ids") ?: return null
        for (i in 0 until ids.length()) {
            val id = ids.optInt(i)
            if (id in mine) return e.optJSONObject("n")?.str(id.toString()).orEmpty() to e.optJSONObject("l")?.strOrNull(id.toString())?.let { Tmdb.IMG + "w92" + it }
        }
        return null
    }

    /** En segundo plano: qué hay en tus plataformas de lo que tienes pendiente */
    suspend fun refresh(force: Boolean = false) {
        if (Tmdb.mode != "live" || Store.myProv.isEmpty()) return
        val now = System.currentTimeMillis()
        val ks = (Store.watchlist + Store.favorites).distinct().filter {
            Regex("^[mt]\\d+$").matches(it) && (force || synchronized(pv) { pv.optJSONObject(it) }?.let { e -> now - e.optLong("t") > 3 * 864e5 } != false)
        }.take(40)
        coroutineScope {
            ks.chunked(3).forEach { ch ->
                ch.map { k -> async { try { setPV(k, Tmdb.api("/${if (k[0] == 'm') "movie" else "tv"}/${k.drop(1)}/watch/providers").optJSONObject("results")?.optJSONObject(Tmdb.REGION)) } catch (e: Exception) { } } }.awaitAll()
            }
        }
        flush(); Bus.bump()
    }
}

/** Nota de IMDb vía OMDb (1.000 consultas al día por clave; tope local de 900) */
object Imdb {
    private const val KEY = "56f78776"
    private const val FILE = "reelog_imdb.json"
    private const val QFILE = "reelog_omdb_day.json"
    private const val DAILY = 900
    private val ir: JSONObject by lazy { Kv.obj(FILE) }
    private var off = false
    private var fails = 0
    private val pending = ConcurrentHashMap.newKeySet<String>()

    fun of(k: String): String? = synchronized(ir) { ir.optJSONObject(k)?.strOrNull("r") }
    fun waiting(k: String) = !off && Tmdb.mode == "live" && synchronized(ir) { !ir.has(k) }

    private fun ttl(m: Title): Long { val y = m.year.toIntOrNull() ?: 0; return (if (y >= java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) - 1) 14 else 60) * 864e5.toLong() }

    suspend fun want(k: String) {
        if (off || Tmdb.mode != "live") return
        val m = Store.item(k) ?: return; if (m.tmdb == 0) return
        val e = synchronized(ir) { ir.optJSONObject(k) }
        if (e != null && System.currentTimeMillis() - e.optLong("t") < (if (e.strOrNull("id") != null) ttl(m) else 30 * 864e5.toLong())) return
        if (!pending.add(k)) return
        try { fetch(m) } catch (x: Exception) { } finally { pending.remove(k) }
    }

    private suspend fun fetch(m: Title) {
        val k = m.key
        var id = m.imdb ?: synchronized(ir) { ir.optJSONObject(k)?.strOrNull("id") }
        if (id == null) {
            id = Tmdb.api("/${m.mt}/${m.tmdb}/external_ids").strOrNull("imdb_id")
            if (id == null) { put(k, null, null); return }
        }
        m.imdb = id
        val q = Kv.obj(QFILE).let { if (it.str("d") == Dates.today()) it else JSONObject().put("d", Dates.today()).put("n", 0) }
        val ours = Search.imdb(id)
        if (ours == null) {
            if (q.optBoolean("stop") || q.optInt("n") >= DAILY) { off = true; return }
            q.put("n", q.optInt("n") + 1); Kv.write(QFILE, q.toString())
        }
        val d = ours ?: try {
            withContext(Dispatchers.IO) {
                Net.http.newCall(Request.Builder().url("https://www.omdbapi.com/?i=$id&apikey=$KEY").build()).execute().use { JSONObject(it.body!!.string()) }
            }
        } catch (e: Exception) { if (++fails >= 3) off = true; return }
        fails = 0
        if (d.str("Response") == "False") {
            val err = d.str("Error")
            when {
                Regex("limit", RegexOption.IGNORE_CASE).containsMatchIn(err) -> { off = true; q.put("stop", true); Kv.write(QFILE, q.toString()) }
                Regex("key", RegexOption.IGNORE_CASE).containsMatchIn(err) -> off = true
                else -> put(k, id, null)
            }
            return
        }
        put(k, id, d.strOrNull("imdbRating")?.takeIf { it != "N/A" })
        Bus.bump()
    }
    private fun put(k: String, id: String?, r: String?) {
        synchronized(ir) {
            ir.put(k, JSONObject().put("id", id ?: JSONObject.NULL).put("r", r ?: JSONObject.NULL).put("t", System.currentTimeMillis()))
            Kv.write(FILE, ir.toString())
        }
    }
}
