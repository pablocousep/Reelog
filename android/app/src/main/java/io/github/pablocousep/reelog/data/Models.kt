package io.github.pablocousep.reelog.data

import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONObject

/** Contador que la interfaz lee para repintarse cuando cambian los datos (biblioteca, catálogo, nube…) */
object Bus {
    val rev = mutableIntStateOf(0)
    fun bump() { rev.intValue++ }
}

data class Season(val n: Int, val count: Int)
data class SE(val s: Int, val e: Int)
data class NextAir(val s: Int, val e: Int, val date: String, val name: String)
data class Ep(val n: Int, val name: String, val date: String, val rt: Int = 0, val ov: String = "", val still: String? = null)
data class Cast(val id: Int, val name: String, val role: String, val photo: String?)
data class Crew(val id: Int, val name: String, val job: String)
data class PersonInfo(val id: Int, val name: String, val photo: String?, val dept: String, val birthday: String?, val deathday: String?,
                      val place: String?, val bio: String, val cast: List<String>, val dir: List<String>)

/** Una película o serie (la «ficha» de la web: CACHE[key]) */
class Title(val key: String) {
    var tmdb = 0
    var mt = ""                 // "movie" | "tv"
    var imdb: String? = null
    var title = ""
    var year = ""
    var date = ""
    var type = ""               // "película" | "serie"
    var rating = 0.0
    var genres: List<String> = emptyList()
    var overview = ""
    var runtime = ""
    var rtMin = 0
    var epRun = 0
    var poster: String? = null
    var backdrop: String? = null
    var seasons: List<Season>? = null
    var epTotal = 0
    var lastAired: SE? = null
    var nextAir: NextAir? = null
    // Videojuegos (g123): plataformas y estudio
    var platforms: List<String> = emptyList()
    var dev = ""
    var stores: List<String> = emptyList()     // tiendas y launchers (steam, epic, riot…)
    var endless = false                        // sin final (Valorant, Fortnite…)
    var anime: Boolean? = null                 // animación japonesa (sección Anime); null = aún no se sabe
    // Libros (b123 de Open Library, c123 de AniList): autor y extensión
    var author = ""
    var pages = 0; var chapters = 0; var volumes = 0
    var status = ""                            // «En publicación», «Finalizado»…

    // Solo en memoria (no se guarda)
    @Volatile var full = false
    var prov: JSONObject? = null
    var cast: List<Cast> = emptyList()
    var crew: List<Crew> = emptyList()
    var trailer: String? = null
    var similar: List<String> = emptyList()
    var premiere = ""
    var shots: List<String> = emptyList()       // capturas (juegos)
    var pub = ""; var modes: List<String> = emptyList(); var saga = ""; var votes = 0
    var ttb: Triple<Int, Int, Int>? = null      // horas: rápido, normal, completo
    var links: Map<String, String> = emptyMap() // tienda → enlace (juegos)
    var ovUrl = ""                              // de dónde sale la sinopsis, si hay que citarlo (Wikipedia)
    var ovSrc = ""                              // wikipedia | mangadex | deepl | openlibrary | anilist (libros)
    var simT = ""                               // título de los parecidos («Más de Carlos Ruiz Zafón»)
    var read: List<ReadLink> = emptyList()      // dónde leerlo (webs oficiales)

    val isSerie get() = type == "serie"
    val isGame get() = key.startsWith("g")
    val isBook get() = Books.isKey(key)

    /** Lo que se guarda en S.items (KEEP de la web) */
    fun slim(): JSONObject = JSONObject().apply {
        put("key", key)
        if (tmdb != 0) put("tmdb", tmdb)
        if (mt.isNotEmpty()) put("mt", mt)
        imdb?.let { put("imdb", it) }
        put("title", title); put("year", year)
        if (date.isNotEmpty()) put("date", date)
        put("type", type); put("rating", rating)
        put("genres", jarr(genres)); put("overview", overview); put("runtime", runtime)
        if (rtMin > 0) put("rtMin", rtMin)
        if (epRun > 0) put("epRun", epRun)
        put("poster", poster ?: JSONObject.NULL); put("backdrop", backdrop ?: JSONObject.NULL)
        seasons?.let { s -> put("seasons", jarr(s.map { JSONObject().put("n", it.n).put("count", it.count) })) }
        if (epTotal > 0) put("epTotal", epTotal)
        if (seasons != null) put("lastAired", lastAired?.let { JSONObject().put("s", it.s).put("e", it.e) } ?: JSONObject.NULL)
        if (seasons != null) put("nextAir", nextAir?.let { JSONObject().put("s", it.s).put("e", it.e).put("date", it.date).put("name", it.name) } ?: JSONObject.NULL)
        if (platforms.isNotEmpty()) put("platforms", jarr(platforms))
        if (dev.isNotEmpty()) put("dev", dev)
        if (stores.isNotEmpty()) put("stores", jarr(stores))
        if (endless) put("endless", true)
        anime?.let { put("anime", it) }
        if (author.isNotEmpty()) put("author", author)
        if (pages > 0) put("pages", pages)
        if (chapters > 0) put("chapters", chapters)
        if (volumes > 0) put("volumes", volumes)
        if (status.isNotEmpty()) put("status", status)
    }

    /** Copia los datos guardados (S.items o la nube) en esta ficha */
    fun absorb(o: JSONObject) {
        tmdb = o.optInt("tmdb", tmdb)
        mt = o.str("mt", mt).ifEmpty { if (key.startsWith("m")) "movie" else if (key.startsWith("t")) "tv" else if (key.startsWith("g")) "game" else if (Books.isKey(key)) "book" else "" }
        imdb = o.strOrNull("imdb") ?: imdb
        title = o.str("title", title); year = o.str("year", year)
        date = o.str("date", date); type = o.str("type", type)
        rating = o.optDouble("rating", rating).let { if (it.isNaN()) 0.0 else it }
        o.optJSONArray("genres")?.let { genres = it.strings().map(::genreEs) }
        overview = o.str("overview", overview); runtime = o.str("runtime", runtime)
        rtMin = o.optInt("rtMin", rtMin); epRun = o.optInt("epRun", epRun)
        if (o.has("poster")) poster = o.strOrNull("poster")
        if (o.has("backdrop")) backdrop = o.strOrNull("backdrop")
        o.optJSONArray("seasons")?.let { a -> seasons = a.objects().map { Season(it.optInt("n"), it.optInt("count")) } }
        epTotal = o.optInt("epTotal", epTotal)
        if (o.has("lastAired")) lastAired = o.optJSONObject("lastAired")?.let { SE(it.optInt("s"), it.optInt("e")) }
        if (o.has("nextAir")) nextAir = o.optJSONObject("nextAir")?.let { NextAir(it.optInt("s"), it.optInt("e"), it.str("date"), it.str("name")) }
        o.optJSONArray("platforms")?.let { platforms = it.strings() }
        dev = o.str("dev", dev)
        o.optJSONArray("stores")?.let { stores = it.strings() }
        if (o.has("endless")) endless = o.optBoolean("endless")
        if (o.has("anime") && !o.isNull("anime")) anime = o.optBoolean("anime")
        author = o.str("author", author)
        pages = o.optInt("pages", pages); chapters = o.optInt("chapters", chapters); volumes = o.optInt("volumes", volumes)
        status = o.str("status", status)
    }
}

data class Act(val k: String, val verb: String, val x: String, val t: Long) {
    fun json(): JSONObject = JSONObject().put("k", k).put("verb", verb).put("x", x).put("t", t)
}

/** Lista propia. extra guarda campos que esta versión no usa (para no perderlos al sincronizar con la web) */
class UList(var id: String, var name: String, val items: MutableList<String>, var tiers: JSONObject, var manual: Boolean, var cover: String?, val extra: JSONObject) {
    fun json(): JSONObject = JSONObject(extra.toString()).apply {
        put("id", id); put("name", name); put("items", jarr(items)); put("tiers", tiers)
        if (manual) put("manual", true) else remove("manual")
        if (cover != null) put("cover", cover) else remove("cover")
    }
    companion object {
        fun from(o: JSONObject): UList {
            val extra = JSONObject(o.toString()).apply { listOf("id", "name", "items", "tiers", "manual", "cover").forEach { remove(it) } }
            return UList(o.str("id"), o.str("name"), o.optJSONArray("items").strings(), o.optJSONObject("tiers") ?: JSONObject(),
                o.optBoolean("manual", false), o.strOrNull("cover"), extra)
        }
    }
}

/** Entrada del diario: un visionado */
class Diary(val id: String, val k: String, var d: String, var r: Int, var note: String, val extra: JSONObject) {
    fun json(): JSONObject = JSONObject(extra.toString()).put("id", id).put("k", k).put("d", d).put("r", r).put("note", note)
    companion object {
        fun from(o: JSONObject): Diary {
            val extra = JSONObject(o.toString()).apply { listOf("id", "k", "d", "r", "note").forEach { remove(it) } }
            return Diary(o.str("id"), o.str("k"), o.str("d"), o.optInt("r"), o.str("note"), extra)
        }
    }
}

data class EpVote(val r: Int, val mvp: String)
data class HomeBlock(val id: String, var on: Boolean)

val HOME_BLOCKS = listOf("hero" to "Destacado de la semana", "cont" to "Continuar viendo", "wl" to "Pendiente de ver",
    "rec" to "Para ti", "trend" to "Tendencias", "movies" to "Películas populares", "series" to "Series que arrasan")

val REACT = listOf("😴" to "Flojo", "😐" to "Normal", "🙂" to "Bien", "😮" to "Muy bueno", "🤯" to "Brutal")

/** Géneros de series que TMDB no traduce al español (también los ya guardados en la biblioteca) */
private val GENRES_ES = mapOf("Action & Adventure" to "Acción y aventura", "Sci-Fi & Fantasy" to "Ciencia ficción y fantasía", "War & Politics" to "Guerra y política",
    "Kids" to "Infantil", "News" to "Noticias", "Reality" to "Telerrealidad", "Soap" to "Telenovela", "Talk" to "Entrevistas")
fun genreEs(n: String) = GENRES_ES[n] ?: n
