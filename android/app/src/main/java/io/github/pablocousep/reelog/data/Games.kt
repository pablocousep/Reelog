package io.github.pablocousep.reelog.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** Secciones de LogEmAll: cada tipo de contenido va por separado (búsqueda, biblioteca, inicio…) */
object Sec {
    const val CINE = "cine"; const val ANIME = "anime"; const val GAMES = "games"; const val BOOKS = "books"
    val ALL = listOf(CINE, ANIME, GAMES, BOOKS)
    fun of(k: String?): String = when {
        k == null -> CINE
        k.startsWith("g") -> GAMES
        Books.isKey(k) -> BOOKS
        Store.item(k)?.anime == true -> ANIME   // el anime va solo en su sección
        else -> CINE
    }
    fun inSec(k: String?, s: String) = of(k) == s
}

/** Mis plataformas de juego: consolas, tiendas y launchers de PC y móvil (igual que la web) */
object GPlat {
    data class P(val id: String, val name: String, val color: Long, val group: String)
    val ALL = listOf(
        P("ps5", "PS5", 0xFF0070D1, "Consolas"), P("ps4", "PS4", 0xFF0070D1, "Consolas"), P("xsx", "Xbox Series", 0xFF107C10, "Consolas"),
        P("xone", "Xbox One", 0xFF107C10, "Consolas"), P("sw2", "Switch 2", 0xFFE60012, "Consolas"), P("sw", "Switch", 0xFFE60012, "Consolas"), P("quest", "Meta Quest", 0xFF0467DF, "Consolas"),
        P("steam", "Steam", 0xFF1B2838, "PC"), P("epic", "Epic Games", 0xFF3A3A3C, "PC"), P("gog", "GOG", 0xFF86328A, "PC"), P("xbox", "Xbox app", 0xFF107C10, "PC"),
        P("riot", "Riot", 0xFFD13639, "PC"), P("bnet", "Battle.net", 0xFF148EFF, "PC"), P("ea", "EA app", 0xFFFF4747, "PC"), P("ubi", "Ubisoft Connect", 0xFF0A5FD8, "PC"),
        P("rockstar", "Rockstar", 0xFFD99A0B, "PC"), P("itch", "itch.io", 0xFFFA5C5C, "PC"),
        P("ios", "iPhone y iPad", 0xFF636366, "Móvil"), P("android", "Android", 0xFF2BB36B, "Móvil"))
    val BY = ALL.associateBy { it.id }
    val STORE = mapOf("steam" to ("Steam" to 0xFF1B2838), "epic" to ("Epic Games Store" to 0xFF3A3A3C), "gog" to ("GOG" to 0xFF86328A), "xbox" to ("Microsoft Store" to 0xFF107C10),
        "riot" to ("Riot Games" to 0xFFD13639), "bnet" to ("Battle.net" to 0xFF148EFF), "ea" to ("EA app" to 0xFFFF4747), "ubi" to ("Ubisoft Connect" to 0xFF0A5FD8),
        "rockstar" to ("Rockstar Games" to 0xFFD99A0B), "itch" to ("itch.io" to 0xFFFA5C5C), "psn" to ("PlayStation Store" to 0xFF0070D1), "eshop" to ("Nintendo eShop" to 0xFFE60012),
        "appstore" to ("App Store" to 0xFF636366), "gplay" to ("Google Play" to 0xFF2BB36B), "meta" to ("Meta Quest Store" to 0xFF0467DF))
    private val PC = setOf("steam", "epic", "gog", "xbox", "riot", "bnet", "ea", "ubi", "rockstar", "itch")
    /** Con qué se juega cada plataforma (las consolas nuevas también juegan a lo de la anterior) */
    private val OF = mapOf("PS5" to listOf("ps5"), "PS4" to listOf("ps4", "ps5"), "Xbox Series" to listOf("xsx"), "Xbox One" to listOf("xone", "xsx"),
        "Switch 2" to listOf("sw2"), "Switch" to listOf("sw", "sw2"), "Meta Quest" to listOf("quest"), "iOS" to listOf("ios"), "Android" to listOf("android"))
    /** Plataformas de un juego: «PC» se llama Windows, y van primero los ordenadores, luego PlayStation, Xbox, Nintendo, Meta Quest y el móvil */
    private val ORD = listOf("PC", "Linux", "Mac", "PS5", "PS4", "PS3", "PS2", "PlayStation", "PS Vita", "PSP", "PS VR2", "Xbox Series", "Xbox One", "Xbox 360", "Xbox",
        "Switch 2", "Switch", "Wii U", "Wii", "GameCube", "Nintendo 64", "3DS", "Nintendo DS", "Game Boy Advance", "Game Boy Color", "Game Boy", "SNES", "NES", "Meta Quest", "iOS", "Android")
    fun name(p: String) = if (p == "PC") "Windows" else p
    fun sorted(l: List<String>) = l.sortedBy { ORD.indexOf(it).let { i -> if (i < 0) 99 else i } }
    /** ¿Puedes jugar en esta plataforma del juego con lo que tienes? */
    fun mine(m: Title, p: String): Boolean {
        val my = Store.myGPlat; if (my.isEmpty()) return false
        return if (p == "PC") m.stores.any { it in PC && it in my } else OF[p].orEmpty().any { it in my }
    }
    /** Lo que tienes y sirve para este juego (en el orden de Mis plataformas) */
    fun onMine(m: Title): List<String> = Store.myGPlat.filter { id ->
        val p = BY[id] ?: return@filter false
        if (p.group == "PC") "PC" in m.platforms && id in m.stores else m.platforms.any { id in OF[it].orEmpty() }
    }
    fun playable(m: Title) = onMine(m).isNotEmpty()
    /** Para el filtro «Dónde jugar»: mis plataformas, Windows, el móvil o una consola (en PS5 también los de PS4, y en Switch 2 los de Switch) */
    fun on(m: Title, p: String): Boolean = when (p) {
        "mine" -> Store.myGPlat.isEmpty() || playable(m)
        "pc" -> "PC" in m.platforms
        "movil" -> "iOS" in m.platforms || "Android" in m.platforms
        else -> m.platforms.any { p in OF[it].orEmpty() }
    }
    fun and(l: List<String>) = if (l.size < 2) l.joinToString("") else l.dropLast(1).joinToString(", ") + " y " + l.last()
}

/**
 * Videojuegos (IGDB) a través de nuestra función de Supabase: ella guarda cada ficha en nuestro propio
 * catálogo (public.media), así que la app nunca habla con IGDB ni lleva sus claves.
 */
object Games {
    private val FN = Cloud.URL + "/functions/v1/games"
    var popular by mutableStateOf<List<Title>>(emptyList())
    var upcoming by mutableStateOf<List<Title>>(emptyList())
    var top by mutableStateOf<List<Title>>(emptyList())
    /** El juego del momento, para el banner del inicio */
    var hero by mutableStateOf<Title?>(null)
    var results by mutableStateOf<List<Title>>(emptyList())
    var q by mutableStateOf("")
    var searching by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var err by mutableStateOf("")          // "" | "sin_claves" | "red"
    private var homeAt = 0L
    private val locks = ConcurrentHashMap<String, Mutex>()

    private suspend fun get(params: Map<String, String>): Any = withContext(Dispatchers.IO) {
        val b = FN.toHttpUrl().newBuilder(); params.forEach { (k, v) -> b.addQueryParameter(k, v) }
        val rq = Request.Builder().url(b.build()).header("apikey", Cloud.KEY).build()
        Net.http.newCall(rq).execute().use { r ->
            val t = r.body?.string().orEmpty()
            if (r.code == 503 && t.contains("sin_claves")) throw HttpError(503, "sin_claves")
            if (!r.isSuccessful) throw HttpError(r.code, "HTTP ${r.code}")
            if (t.trimStart().startsWith("[")) JSONArray(t) else JSONObject(t)
        }
    }

    /** Pasa una ficha del servidor al catálogo en memoria (sin pisar la ficha completa con una resumida) */
    fun absorb(o: JSONObject): Title? {
        val k = o.str("key").takeIf { it.startsWith("g") } ?: return null
        val t = Store.cache.getOrPut(k) { Title(k) }
        t.mt = "game"; t.type = "juego"
        t.title = o.str("title", t.title); t.year = o.str("year", t.year); t.date = o.str("date", t.date)
        t.rating = o.optDouble("rating", t.rating).let { if (it.isNaN()) 0.0 else it }
        t.votes = o.optInt("votes", t.votes)
        o.strOrNull("poster")?.let { t.poster = it }
        o.optJSONArray("platforms")?.let { t.platforms = it.strings() }
        o.optJSONArray("stores")?.let { t.stores = it.strings() }
        if (o.has("endless")) t.endless = o.optBoolean("endless")
        if (t.endless && t.key in Store.watched) { Store.unfinish(t.key); Store.remember(t.key); Store.save() }
        if (t.backdrop == null) o.strOrNull("backdrop")?.takeIf { it.startsWith("https://") }?.let { t.backdrop = it }   // el destacado ya trae su imagen grande
        o.optJSONArray("genres")?.let { if (it.length() > 0 || t.genres.isEmpty()) t.genres = it.strings() }
        if (o.optBoolean("full")) {
            t.overview = o.str("overview").ifEmpty { o.str("story") }
            t.ovUrl = if (o.str("ovSrc") == "wikipedia") o.str("ovUrl").takeIf { it.startsWith("https://") }.orEmpty() else ""
            t.backdrop = o.strOrNull("backdrop") ?: t.backdrop
            t.shots = o.optJSONArray("shots").strings()
            t.trailer = o.optJSONArray("videos").objects().firstOrNull { it.str("name").contains("trailer", true) }?.str("id")
                ?: o.optJSONArray("videos").objects().firstOrNull()?.str("id")
            t.dev = o.optJSONArray("dev").strings().joinToString(", ")
            t.pub = o.optJSONArray("pub").strings().joinToString(", ")
            t.modes = o.optJSONArray("modes").strings()
            t.saga = o.str("saga")
            t.ttb = o.optJSONObject("ttb")?.let { Triple(it.optInt("h"), it.optInt("n"), it.optInt("c")) }?.takeIf { it.first + it.second + it.third > 0 }
            t.similar = o.optJSONArray("similar").objects().mapNotNull { absorb(it)?.key }
            t.links = o.optJSONObject("links")?.let { l -> l.keys().asSequence().mapNotNull { id -> l.str(id).takeIf { GPlat.STORE.containsKey(id) && Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(it) }?.let { id to it } }.toMap() } ?: emptyMap()
            t.full = true
        }
        return t
    }
    private fun list(a: Any): List<Title> = (a as? JSONArray).objects().mapNotNull { absorb(it) }

    private fun fail(e: Exception) { err = if (e is HttpError && e.message == "sin_claves") "sin_claves" else "red" }

    /** Inicio de Juegos: populares, próximos lanzamientos y lo mejor del año (se refresca cada 6 h) */
    suspend fun loadHome(force: Boolean = false) {
        if (loading || (!force && popular.isNotEmpty() && System.currentTimeMillis() - homeAt < 6 * 3600_000)) return
        loading = true
        try {
            coroutineScope {
                val p = async { list(get(mapOf("op" to "popular"))) }
                val u = async { list(get(mapOf("op" to "upcoming"))) }
                val t = async { list(get(mapOf("op" to "top"))) }
                val f = async { try { list(get(mapOf("op" to "featured"))) } catch (e: Exception) { emptyList() } }   // si falla, sin banner
                popular = p.await(); upcoming = u.await(); top = t.await(); hero = f.await().firstOrNull { it.backdrop != null }
            }
            err = ""; homeAt = System.currentTimeMillis()
        } catch (e: Exception) { fail(e) } finally { loading = false; Bus.bump() }
    }

    suspend fun search(text: String) {
        val s = text.trim()
        if (s.length < 2) { results = emptyList(); return }
        searching = true
        try { val l = list(Search.list("games", s) { get(mapOf("op" to "search", "q" to s)) }); if (q.trim() == s) { results = l; err = "" } }
        catch (e: Exception) { fail(e) } finally { if (q.trim() == s) searching = false }
    }

    /** Ficha completa (capturas, tráiler, estudio, duración, similares) */
    suspend fun ensureFull(m: Title): Title {
        if (m.full || !m.isGame) return m
        val lock = locks.getOrPut(m.key) { Mutex() }
        lock.withLock {
            if (m.full) return m
            try { (get(mapOf("op" to "game", "id" to m.key.drop(1))) as? JSONObject)?.let { absorb(it) }; Bus.bump() }
            catch (e: Exception) { fail(e) }
        }
        return m
    }
}
