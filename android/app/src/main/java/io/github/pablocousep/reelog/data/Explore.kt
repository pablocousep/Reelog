package io.github.pablocousep.reelog.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.Calendar

data class YearRange(val l: String, val a: Int, val b: Int)
data class Filters(val type: String = "all", val year: Int = -1, val min: Int = 0, val sort: String = "popular", val prov: String = "", val rt: Int = 0) {
    val count get() = listOf(type != "all", year >= 0, min > 0, sort != "popular", prov.isNotEmpty(), rt > 0).count { it }
}

/** Explorar (en Inicio): búsqueda, género, filtros y páginas infinitas */
object Explore {
    private val CY = Calendar.getInstance().get(Calendar.YEAR)
    val YEARS = listOf(YearRange("$CY", CY, CY), YearRange("${CY - 1}", CY - 1, CY - 1), YearRange("${CY - 2}", CY - 2, CY - 2),
        YearRange("2020s", 2020, 2029), YearRange("2010s", 2010, 2019), YearRange("2000s", 2000, 2009), YearRange("Antes de 2000", 1880, 1999))

    var q by mutableStateOf("")
    var genre by mutableStateOf<String?>(null)     // nombre del género
    var f by mutableStateOf(Filters())
    var items by mutableStateOf<List<Title>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var page = 0; var total = 1; private var token = 0
    /** Resultados de la búsqueda que se han quedado en la otra sección (Cine ↔ Anime): para ofrecer «Ver en Anime» */
    var other by mutableStateOf(0)
    private val anime get() = Tmdb.sec == Sec.ANIME
    private val seen = mutableSetOf<String>()

    val exploring get() = q.isNotBlank() || genre != null || f.count > 0
    val atEnd get() = page >= total

    fun genreList(): List<String> = (if (f.type == "tv") Tmdb.tlist else Tmdb.mlist).filter { !(anime && it.first == 16) }.map { it.second }

    fun label(): String {
        if (q.isNotBlank()) return "Resultados"
        val p = mutableListOf<String>()
        genre?.let { p.add(it) }
        if (f.type == "movie") p.add("Películas"); if (f.type == "tv") p.add("Series")
        if (f.year >= 0) p.add(YEARS[f.year].l); if (f.min > 0) p.add("${f.min}+")
        if (f.prov.isNotEmpty()) p.add(if (f.prov == "mine") "Mis plataformas" else Tmdb.provs.find { it.id.toString() == f.prov }?.name ?: "En streaming")
        if (f.rt > 0) p.add("≤ ${f.rt} min")
        return if (p.isNotEmpty()) p.joinToString(" · ") else if (anime) "Anime popular" else "Tendencias"
    }

    private fun passes(m: Title): Boolean {
        if (f.type == "movie" && m.type != "película") return false
        if (f.type == "tv" && m.type != "serie") return false
        if (genre != null && genre !in m.genres) return false
        if (f.year >= 0) { val y = m.year.toIntOrNull() ?: return false; val r = YEARS[f.year]; if (y < r.a || y > r.b) return false }
        if (f.min > 0 && m.rating < f.min) return false
        return true
    }

    private fun params(type: String, page: Int): Map<String, Any>? {
        val p = mutableMapOf<String, Any>("page" to page, "include_adult" to "false")
        val df = if (type == "movie") "primary_release_date" else "first_air_date"
        genre?.let { g -> val id = (if (type == "movie") Tmdb.mlist else Tmdb.tlist).find { it.second == g }?.first ?: return null; p["with_genres"] = id }
        if (f.year >= 0) { val r = YEARS[f.year]; p["$df.gte"] = "${r.a}-01-01"; p["$df.lte"] = "${r.b}-12-31" }
        var vc = 0
        if (f.min > 0) { p["vote_average.gte"] = f.min; vc = 100 }
        when (f.sort) {
            "top" -> { p["sort_by"] = "vote_average.desc"; vc = 300 }
            "recent" -> { p["sort_by"] = "$df.desc"; val lte = p["$df.lte"] as String?; if (lte == null || lte > Dates.today()) p["$df.lte"] = Dates.today(); vc = maxOf(vc, 20) }
            else -> p["sort_by"] = "popularity.desc"
        }
        if (vc > 0) p["vote_count.gte"] = vc
        if (f.prov.isNotEmpty()) {
            p["with_watch_providers"] = if (f.prov == "mine") Store.myProv.joinToString("|") else f.prov
            p["watch_region"] = Tmdb.REGION; p["with_watch_monetization_types"] = "flatrate|free|ads"
        }
        if (f.rt > 0) { p["with_runtime.lte"] = f.rt; p["with_runtime.gte"] = 1 }
        if (anime) {   // solo animación japonesa, y sin lo infantil si no se pide un género
            p["with_original_language"] = "ja"; p["with_genres"] = p["with_genres"]?.let { "16,$it" } ?: "16"
            if (type == "tv" && genre == null) p["without_genres"] = "10762"
            if (!p.containsKey("vote_count.gte")) p["vote_count.gte"] = 30
        }
        return p
    }

    private suspend fun fetchPage(page: Int): Pair<List<Title>, Int> {
        val qq = q.trim(); val a = anime
        val mine = { l: List<Title> -> l.filter { (it.anime == true) == a } }   // cada sección, lo suyo
        if (qq.isNotEmpty()) {
            val d = Search.tmdb(f.type, qq, page) { Tmdb.direct(if (f.type == "all") "/search/multi" else "/search/${f.type}", mapOf("query" to qq, "page" to page, "include_adult" to "false")) }
            val all = Tmdb.mapAll(d, if (f.type == "all") null else f.type).filter(::passes)
            other += all.count { it.poster != null && (it.anime == true) != a }
            return mine(all) to d.optInt("total_pages", 1)
        }
        if (f.count == 0 && genre == null && !a) { val d = Tmdb.api("/trending/all/week", mapOf("page" to page)); return mine(Tmdb.mapAll(d)) to d.optInt("total_pages", 1) }
        val types = if (f.type == "all") listOf("movie", "tv") else listOf(f.type)
        val rs = coroutineScope {
            types.map { t -> async { params(t, page)?.let { p -> val d = Tmdb.api("/discover/$t", p); Tmdb.mapAll(d, t) to d.optInt("total_pages", 1) } ?: (emptyList<Title>() to 0) } }.awaitAll()
        }
        val out = mutableListOf<Title>(); val mx = rs.maxOf { it.first.size }
        for (i in 0 until mx) rs.forEach { r -> r.first.getOrNull(i)?.let(out::add) }
        return mine(out).filter { !a || Tmdb.latin.matches(it.title) } to maxOf(1, rs.maxOf { it.second })
    }

    suspend fun load(reset: Boolean) {
        if (reset) { token++; page = 0; total = 1; seen.clear(); items = emptyList(); error = null; loading = false; other = 0 }
        if (loading || page >= total || Tmdb.mode != "live") return
        val tk = token; loading = true
        try {
            // Con el filtro de sección, una página puede quedarse vacía: se pide la siguiente (hasta 5)
            var tries = 0; var fresh: List<Title>
            do {
                val (l, t) = fetchPage(page + 1)
                if (tk != token) return
                page++; total = minOf(t, 500)
                fresh = l.filter { it.poster != null && seen.add(it.key) }
            } while (fresh.isEmpty() && page < total && ++tries < 5)
            items = items + fresh
            if (items.isEmpty()) total = page   // cinco páginas sin nada de esta sección: se da por terminado (y se dice), no se queda en blanco
        } catch (e: Exception) {
            if (tk == token && page == 0) error = "Sin conexión."
        } finally { if (tk == token) loading = false }
    }
}
