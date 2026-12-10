package io.github.pablocousep.reelog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

data class WatchProvider(val id: Int, val name: String)

data class MediaTitle(
    val id: Int,
    val type: String,
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseDate: String,
    val rating: Double,
    val popularity: Double = 0.0
) {
    val key: String get() = "${if (type == "tv") "t" else "m"}$id"
    val posterUrl: String? get() = posterPath?.let { "https://image.tmdb.org/t/p/w500$it" }
    val backdropUrl: String? get() = backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" }
}

class TmdbRepository {
    companion object {
        private const val BASE = "https://api.themoviedb.org/3"
        const val API_KEY = "0661f2726abec723e64f2433c5da3c22"
    }

    suspend fun trending(page: Int = 1): List<MediaTitle> = list("trending/all/week", page = page)
    suspend fun popularMovies(page: Int = 1): List<MediaTitle> = list("movie/popular", page = page)
    suspend fun popularSeries(page: Int = 1): List<MediaTitle> = list("tv/popular", page = page)
    suspend fun upcomingMovies(page: Int = 1): List<MediaTitle> =
        list("movie/upcoming", mapOf("region" to "ES"), page)

    suspend fun upcomingSeries(
        fromDate: String = java.time.LocalDate.now().toString(),
        page: Int = 1,
        toDate: String? = null
    ): List<MediaTitle> {
        val start = try { java.time.LocalDate.parse(fromDate) }
            catch (_: Exception) { error("Fecha inicial del calendario no válida.") }
        val end = try { toDate?.let { java.time.LocalDate.parse(it) } ?: start.plusDays(150) }
            catch (_: Exception) { error("Fecha final del calendario no válida.") }
        require(!end.isBefore(start)) { "El intervalo del calendario no es válido." }
        return list("discover/tv", mapOf(
            "first_air_date.gte" to start.toString(),
            "first_air_date.lte" to end.toString(),
            "sort_by" to "first_air_date.asc",
            "include_null_first_air_dates" to "false"
        ), page)
    }
    /** Fetches the lightweight series metadata needed for progress and next-episode summaries. */
    suspend fun seriesDetails(mediaKey: String): JSONObject = withContext(Dispatchers.IO) {
        require(mediaKey.matches(Regex("t\\d+"))) { "Serie no válida." }
        get("tv/${mediaKey.drop(1)}", emptyMap())
    }

    suspend fun search(query: String, page: Int = 1): List<MediaTitle> {
        if (query.isBlank()) return emptyList()
        return list("search/multi", mapOf("query" to query, "include_adult" to "false"), page)
    }

    /** Discover films and series with the filters supported by TMDB Discover. */
    suspend fun discover(
        type: String,
        year: Int?,
        minRating: Double,
        sort: String,
        providerId: Int?,
        page: Int = 1,
        maxRuntime: Int? = null,
        providerIds: List<Int> = emptyList()
    ): List<MediaTitle> = withContext(Dispatchers.IO) {
        require(type in setOf("Todo", "Películas", "Series")) { "Tipo de catálogo no válido." }
        require(year == null || year in 1870..2100) { "Año no válido." }
        require(minRating in 0.0..10.0) { "La nota mínima debe estar entre 0 y 10." }
        require(maxRuntime == null || maxRuntime in 1..400) { "La duración máxima no es válida." }
        require(providerIds.size <= 30 && providerIds.all { it > 0 }) { "La selección de plataformas no es válida." }
        require(page in 1..500) { "Página TMDB no válida." }
        val kinds = when (type) {
            "Películas" -> listOf("movie")
            "Series" -> listOf("tv")
            else -> listOf("movie", "tv")
        }
        val results = kinds.flatMap { kind ->
            val params = linkedMapOf(
                "include_adult" to "false",
                "sort_by" to when (sort) {
                    "Mejor valoradas" -> "vote_average.desc"
                    "Más recientes" -> if (kind == "tv") "first_air_date.desc" else "primary_release_date.desc"
                    else -> "popularity.desc"
                },
                "vote_count.gte" to "20"
            )
            if (year != null) params[if (kind == "tv") "first_air_date_year" else "primary_release_year"] = year.toString()
            if (minRating > 0.0) params["vote_average.gte"] = minRating.toString()
            if (maxRuntime != null) params["with_runtime.lte"] = maxRuntime.toString()
            val providerFilter = providerIds.distinct().take(30).takeIf { it.isNotEmpty() }
                ?.joinToString("|") ?: providerId?.toString()
            if (providerFilter != null) {
                params["with_watch_providers"] = providerFilter
                params["watch_region"] = "ES"
                params["with_watch_monetization_types"] = "flatrate|free|ads"
            }
            list("discover/$kind", params, page)
        }
        when (sort) {
            "Mejor valoradas" -> results.sortedByDescending { it.rating }
            "Más recientes" -> results.sortedByDescending { it.releaseDate }
            else -> results.sortedByDescending { it.popularity }
        }
    }

    /** Returns the current TMDB streaming-provider catalogue for Spain. */
    suspend fun watchProviders(): List<WatchProvider> = withContext(Dispatchers.IO) {
        val providers = linkedMapOf<Int, WatchProvider>()
        listOf("movie", "tv").forEach { kind ->
            val rows = get("watch/providers/$kind", mapOf("watch_region" to "ES")).optJSONArray("results")
                ?: return@forEach
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val id = row.optInt("provider_id")
                val name = row.optString("provider_name")
                if (id > 0 && name.isNotBlank()) providers[id] = WatchProvider(id, name)
            }
        }
        providers.values.sortedBy { it.name.lowercase() }.take(30)
    }

    suspend fun byKey(key: String): MediaTitle? = withContext(Dispatchers.IO) {
        if (!key.matches(Regex("[mt]\\d+"))) return@withContext null
        val type = if (key.startsWith("t")) "tv" else "movie"
        val json = get("$type/${key.drop(1)}", emptyMap())
        MediaTitle(json.optInt("id"), type, json.optString(if (type == "tv") "name" else "title"),
            json.optString("overview"), json.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
            json.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
            json.optString(if (type == "tv") "first_air_date" else "release_date"), json.optDouble("vote_average"))
    }
    suspend fun details(item: MediaTitle): JSONObject = withContext(Dispatchers.IO) {
        get("${item.type}/${item.id}", mapOf("append_to_response" to "credits,videos,watch/providers,recommendations,similar"))
    }

    /** Loads a TMDB person's biography and combined filmography for the native credits sheet. */
    suspend fun personDetails(personId: Int): JSONObject = withContext(Dispatchers.IO) {
        require(personId > 0) { "Persona no válida." }
        val details = get("person/$personId", mapOf("append_to_response" to "combined_credits"))
        if (details.optString("biography").isBlank()) {
            val english = runCatching { get("person/$personId", mapOf("language" to "en-US")) }
                .getOrNull()?.optString("biography").orEmpty()
            if (english.isNotBlank()) details.put("biography", english)
        }
        details
    }

    suspend fun seasonDetails(item: MediaTitle, seasonNumber: Int): JSONObject = withContext(Dispatchers.IO) {
        require(item.type == "tv" && seasonNumber > 0)
        get("tv/${item.id}/season/$seasonNumber", emptyMap())
    }
    private suspend fun list(path: String, extra: Map<String, String> = emptyMap(), page: Int = 1): List<MediaTitle> =
        withContext(Dispatchers.IO) {
            require(page in 1..500) { "Página TMDB no válida." }
            val json = get(path, extra + mapOf("page" to page.toString()))
            val rows = json.optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until rows.length()) {
                    val o = rows.optJSONObject(i) ?: continue
                    val mediaType = when (o.optString("media_type")) {
                        "tv" -> "tv"
                        "movie" -> "movie"
                        else -> when {
                            path.startsWith("tv/") || path.endsWith("/tv") -> "tv"
                            path.startsWith("movie/") || path.endsWith("/movie") -> "movie"
                            else -> continue
                        }
                    }
                    val name = o.optString(if (mediaType == "tv") "name" else "title")
                    if (name.isBlank()) continue
                    add(MediaTitle(
                        o.optInt("id"), mediaType, name, o.optString("overview"),
                        o.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
                        o.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
                        o.optString(if (mediaType == "tv") "first_air_date" else "release_date"),
                        o.optDouble("vote_average"),
                        o.optDouble("popularity")
                    ))
                }
            }
        }

    private fun get(path: String, params: Map<String, String>): JSONObject {
        val queryParams = linkedMapOf("api_key" to API_KEY, "language" to "es-ES", "region" to "ES")
        queryParams.putAll(params)
        val query = queryParams.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        val connection = (URL("$BASE/$path?$query").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
        }
        try {
            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) error("TMDB no disponible ($status). Comprueba la conexión.")
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name())
}
