package io.github.pablocousep.reelog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

data class MediaTitle(
    val id: Int,
    val type: String,
    val title: String,
    val overview: String,
    val posterPath: String?,
    val backdropPath: String?,
    val releaseDate: String,
    val rating: Double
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
    suspend fun search(query: String, page: Int = 1): List<MediaTitle> {
        if (query.isBlank()) return emptyList()
        return list("search/multi", mapOf("query" to query, "include_adult" to "false"), page)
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
                        else -> if (path.startsWith("tv/")) "tv" else if (path.startsWith("movie/")) "movie" else continue
                    }
                    val name = o.optString(if (mediaType == "tv") "name" else "title")
                    if (name.isBlank()) continue
                    add(MediaTitle(
                        o.optInt("id"), mediaType, name, o.optString("overview"),
                        o.optString("poster_path").takeIf { it.isNotBlank() && it != "null" },
                        o.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
                        o.optString(if (mediaType == "tv") "first_air_date" else "release_date"),
                        o.optDouble("vote_average")
                    ))
                }
            }
        }

    private fun get(path: String, params: Map<String, String>): JSONObject {
        val query = (params + mapOf("api_key" to API_KEY, "language" to "es-ES", "region" to "ES"))
            .entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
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
