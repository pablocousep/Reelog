package io.github.pablocousep.reelog.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** Dónde leerlo: una web oficial (la que enlaza AniList) */
data class ReadLink(val site: String, val url: String)

/** Filtros del Inicio de Libros: tipo (también en la fila de arriba) y género. Se guardan en este dispositivo */
data class BFilters(val t: String = "all", val g: String = "") {
    val count get() = (if (t != "all") 1 else 0) + (if (g.isNotEmpty()) 1 else 0)
    fun pass(m: Title) = typeOk(m, t) && (g.isEmpty() || g in m.genres)
    val title get() = listOfNotNull(TYPES.firstOrNull { it.first == t }?.second?.takeIf { t != "all" || g.isEmpty() }, g.ifEmpty { null }).joinToString(" · ")
    companion object {
        val TYPES = listOf("all" to "Todo", "libro" to "Libros", "manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua", "novela" to "Novelas ligeras")
        /** Los géneros de libros vienen de Open Library y los de manga de AniList: cada tipo enseña los suyos */
        val GEN_OL = listOf("Fantasía", "Ciencia ficción", "Romance", "Misterio", "Thriller", "Terror", "Aventura", "Comedia", "Sobrenatural", "Deportes",
            "Histórica", "Juvenil", "Clásicos", "Biografía", "Historia", "Autoayuda", "Poesía", "Filosofía")
        val GEN_AL = listOf("Fantasía", "Ciencia ficción", "Romance", "Misterio", "Thriller", "Terror", "Aventura", "Acción", "Comedia", "Drama", "Psicológico",
            "Sobrenatural", "Deportes", "Recuentos de la vida")
        val GEN = (GEN_AL + GEN_OL).distinct()
        fun genOk(g: String, t: String) = g.isEmpty() || (if (t == "all") g in GEN else if (t == "libro") g in GEN_OL else g in GEN_AL)
        fun typeOk(m: Title, t: String) = when (t) {
            "all" -> true; "libro" -> m.type == "libro" || m.type == "cómic"; "novela" -> m.type == "novela ligera"; else -> m.type == t
        }
        fun load(): BFilters = try {
            val o = Kv.read("reelog_bf")?.let { JSONObject(it) }
            val t = o?.optString("t")?.takeIf { v -> TYPES.any { it.first == v } } ?: "all"
            BFilters(t, o?.optString("g").orEmpty().takeIf { genOk(it, t) } ?: "")
        } catch (e: Exception) { BFilters() }
    }
}

/**
 * Libros (Open Library) y manga, manhwa, manhua y novelas ligeras (AniList) a través de nuestra función de Supabase,
 * que guarda cada ficha en nuestro propio catálogo y trae la sinopsis en español (MangaDex, Wikipedia).
 * Claves: b + número de la obra de Open Library · c + identificador de AniList
 */
object Books {
    private val FN = Cloud.URL + "/functions/v1/books"
    val TYPES = setOf("libro", "cómic", "manga", "manhwa", "manhua", "novela ligera")
    fun isKey(k: String?) = k != null && k.length > 1 && (k[0] == 'b' || k[0] == 'c') && k[1].isDigit()

    class Rail(val id: String, val t: String, val l: List<Title>)
    var home by mutableStateOf<List<Rail>?>(null)
    var hero by mutableStateOf<List<Title>>(emptyList())
    var results by mutableStateOf<List<Title>>(emptyList())
    var q by mutableStateOf("")
    var searching by mutableStateOf(false)
    var loading by mutableStateOf(false)
    var err by mutableStateOf("")          // "" | "red"
    private var homeAt = 0L; private var failAt = 0L
    private val locks = ConcurrentHashMap<String, Mutex>()
    // Con filtros: todo lo de ese tipo y género, página a página
    var br by mutableStateOf<List<Title>>(emptyList())
    var brBusy by mutableStateOf(false)
    var brEnd by mutableStateOf(false)
    private var brP = 0; private var brTok = 0

    /** Al tocar el título de una fila del Inicio se abre todo lo de ese tipo */
    val RAIL = mapOf("books" to ("libro" to ""), "manga" to ("manga" to ""), "manhwa" to ("manhwa" to ""), "manhua" to ("manhua" to ""), "novel" to ("novela" to ""), "classics" to ("libro" to "Clásicos"))

    private suspend fun get(params: Map<String, String>): Any = withContext(Dispatchers.IO) {
        val b = FN.toHttpUrl().newBuilder(); params.forEach { (k, v) -> b.addQueryParameter(k, v) }
        val rq = Request.Builder().url(b.build()).header("apikey", Cloud.KEY).build()
        Net.http.newCall(rq).execute().use { r ->
            val t = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw HttpError(r.code, "HTTP ${r.code}")
            if (t.trimStart().startsWith("[")) JSONArray(t) else JSONObject(t)
        }
    }

    private fun img(u: String?) = u?.takeIf { it.startsWith("https://covers.openlibrary.org/") || it.startsWith("https://s4.anilist.co/") }

    /** Pasa una ficha del servidor al catálogo en memoria (sin pisar la ficha completa con una resumida) */
    fun absorb(o: JSONObject): Title? {
        val k = o.str("key").takeIf { Regex("^[bc]\\d{1,10}$").matches(it) } ?: return null
        val t = Store.cache.getOrPut(k) { Title(k) }
        fun n(f: String) = o.optInt(f, 0).coerceIn(0, 100000)
        t.mt = "book"; t.type = o.str("type").takeIf { it in TYPES } ?: t.type.ifEmpty { "libro" }
        t.title = o.str("title", t.title).take(200); t.year = o.str("year", t.year)
        t.rating = o.optDouble("rating", t.rating).let { if (it.isNaN()) 0.0 else it }
        t.votes = o.optInt("votes", t.votes)
        t.author = o.str("author", t.author).take(120)
        img(o.strOrNull("poster"))?.let { t.poster = it }
        if (t.backdrop == null) img(o.strOrNull("backdrop"))?.let { t.backdrop = it }
        if (n("pages") > 0) t.pages = n("pages"); if (n("chapters") > 0) t.chapters = n("chapters"); if (n("volumes") > 0) t.volumes = n("volumes")
        if (o.has("status")) t.status = o.str("status").take(40)
        o.optJSONArray("genres")?.let { if (it.length() > 0 || t.genres.isEmpty()) t.genres = it.strings().take(6) }
        if (o.optBoolean("full")) {
            t.overview = o.str("overview"); t.ovSrc = o.str("ovSrc")
            t.ovUrl = if (t.ovSrc == "wikipedia") o.str("ovUrl").takeIf { it.startsWith("https://") }.orEmpty() else ""
            t.pub = o.str("publisher").take(80); t.simT = o.str("simT").take(80)
            t.similar = o.optJSONArray("similar").objects().mapNotNull { absorb(it)?.key }
            t.read = o.optJSONArray("read").objects().mapNotNull { r -> ReadLink(r.str("site").take(40), r.str("url")).takeIf { it.site.isNotEmpty() && it.url.startsWith("https://") } }
            t.links = o.optJSONObject("links")?.let { l -> listOf("openlibrary", "anilist").mapNotNull { id -> l.str(id).takeIf { it.startsWith("https://") }?.let { id to it } }.toMap() } ?: emptyMap()
            t.full = true
        }
        return t
    }
    private fun list(a: Any?): List<Title> = (a as? JSONArray).objects().mapNotNull { absorb(it) }

    /** Inicio de Libros: destacado y filas (se refresca cada 6 h; si falla, como mucho un intento por minuto) */
    suspend fun loadHome(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (loading || (!force && home != null && now - homeAt < 6 * 3600_000) || (!force && err.isNotEmpty() && now - failAt < 60_000)) return
        loading = true
        try {
            val d = get(mapOf("op" to "home")) as JSONObject
            home = d.optJSONArray("rails").objects().map { Rail(it.str("id"), it.str("t"), list(it.optJSONArray("l"))) }.filter { it.l.isNotEmpty() }
            hero = list(d.optJSONArray("hero")).filter { it.backdrop != null }
            err = ""; homeAt = System.currentTimeMillis()
        } catch (e: Exception) { err = "red"; failAt = System.currentTimeMillis() } finally { loading = false; Bus.bump() }
    }

    suspend fun search(text: String) {
        val s = text.trim()
        if (s.length < 2) { results = emptyList(); return }
        searching = true
        try { val l = list(Search.list("books", s) { get(mapOf("op" to "search", "q" to s)) }); if (q.trim() == s) { results = l; err = "" } }
        catch (e: Exception) { if (q.trim() == s) err = "red" } finally { if (q.trim() == s) searching = false }
    }

    fun resetBrowse() { brTok++; br = emptyList(); brP = 0; brEnd = false; brBusy = false }
    suspend fun browse(f: BFilters) {
        if (brBusy || brEnd) return
        val tk = brTok; brBusy = true
        try {
            val l = list(get(mapOf("op" to "browse", "t" to f.t, "g" to f.g, "p" to "${brP + 1}")))
            if (tk != brTok) return
            val seen = br.map { it.key }.toSet(); val add = l.filter { it.key !in seen }
            br = br + add; brP++; if (add.isEmpty() || brP >= 20) brEnd = true; err = ""
        } catch (e: Exception) { if (tk == brTok) { err = "red"; brEnd = true } }
        finally { if (tk == brTok) brBusy = false; Bus.bump() }
    }

    /** Ficha completa: sinopsis en español, editorial, dónde leerlo y parecidos */
    suspend fun ensureFull(m: Title): Title {
        if (m.full || !m.isBook) return m
        val lock = locks.getOrPut(m.key) { Mutex() }
        lock.withLock {
            if (m.full) return m
            try { (get(mapOf("op" to "item", "id" to m.key)) as? JSONObject)?.let { absorb(it) }; err = ""; if (m.key in Store.remembered) Store.save(); Bus.bump() }
            catch (e: Exception) { err = "red" }
        }
        return m
    }

    /* ---------------- Progreso de lectura: páginas (libros), capítulos (manga) o volúmenes (novelas ligeras sin capítulos) ---------------- */

    fun unit(m: Title) = if (m.type == "libro" || m.type == "cómic") "p" else if (m.type == "novela ligera" && m.chapters == 0) "v" else "c"
    fun total(m: Title) = when (unit(m)) { "p" -> m.pages; "v" -> m.volumes; else -> m.chapters }
    fun step(m: Title) = if (unit(m) == "p") 10 else 1
    val WORD = mapOf("p" to Triple("Página", "Pág.", "páginas"), "c" to Triple("Capítulo", "Cap.", "capítulos"), "v" to Triple("Volumen", "Vol.", "volúmenes"))
    fun pg(k: String) = Store.games[k]?.optInt("pg") ?: 0
    fun pct(m: Title): Int { val t = total(m); return if (t > 0) minOf(100, Math.round(pg(m.key) * 100f / t)) else 0 }
    fun progTxt(m: Title): String {
        val w = WORD.getValue(unit(m)); val p = pg(m.key); val t = total(m)
        return if (p == 0) "Sin empezar" else if (t > 0) "${w.second} $p de $t" else "${w.first} $p"
    }
    /** Apunta por dónde vas (y si no lo estabas leyendo, pasa a «Leyendo»). true si has llegado al final */
    fun setPg(k: String, n0: Int): Boolean {
        val m = Store.item(k) ?: return false
        val t = total(m); var n = maxOf(0, n0); if (t > 0) n = minOf(n, t)
        if (Store.gameState(k) != "playing") Store.setGameState(k, "playing")
        val o = JSONObject((Store.games[k] ?: JSONObject()).toString()).put("st", "playing")
        if (n > 0) o.put("pg", n) else o.remove("pg")
        Store.games[k] = o; Store.remember(k); Store.save(); Bus.bump()
        return t > 0 && n >= t
    }
}
