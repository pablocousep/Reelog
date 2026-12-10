package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.time.LocalDate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

data class ExternalImportRecord(
    val title: String,
    val year: Int? = null,
    val type: String? = null,
    val tmdbId: Int? = null,
    val watched: Boolean = false,
    val watchlist: Boolean = false,
    val rating: Int? = null,
    val date: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val favorite: Boolean = false
)

object ExternalImportParser {
    fun parse(fileName: String, raw: String): List<ExternalImportRecord> {
        val text = raw.removePrefix("\uFEFF").trim()
        require(text.isNotEmpty()) { "El archivo está vacío." }
        val records = if (text.startsWith("{") || text.startsWith("[")) {
            parseJson(fileName.lowercase(Locale.ROOT), JSONObjectOrArray(text))
        } else parseCsv(fileName.lowercase(Locale.ROOT), text)
        require(records.isNotEmpty()) { "No se han encontrado títulos reconocibles en el archivo." }
        return records
    }

    fun parseBytes(fileName: String, bytes: ByteArray): List<ExternalImportRecord> {
        require(bytes.isNotEmpty()) { "El archivo está vacío." }
        if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4b.toByte()) {
            val result = mutableListOf<ExternalImportRecord>()
            var expandedBytes = 0L
            var entries = 0
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    require(entries <= 500) { "El ZIP contiene demasiados archivos." }
                    val relevant = !entry.isDirectory && (entry.name.endsWith(".csv", true) || entry.name.endsWith(".json", true))
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = zip.read(buffer)
                        if (count < 0) break
                        expandedBytes += count
                        require(expandedBytes <= 100L * 1024 * 1024) { "El ZIP supera el límite de 100 MB descomprimidos." }
                        if (relevant) output.write(buffer, 0, count)
                    }
                    if (relevant) {
                        val content = output.toByteArray().toString(Charsets.UTF_8)
                        runCatching { parse(entry.name, content) }.getOrNull()?.let { result.addAll(it) }
                    }
                    zip.closeEntry()
                }
            }
            require(result.isNotEmpty()) { "El ZIP no contiene exportaciones CSV o JSON reconocibles." }
            return result
        }
        return parse(fileName, bytes.toString(Charsets.UTF_8))
    }

    fun encode(records: List<ExternalImportRecord>): String {
        val array = JSONArray()
        records.forEach { r ->
            val item = JSONObject().put("title", r.title).put("watched", r.watched).put("watchlist", r.watchlist)
            r.year?.let { item.put("year", it) }
            r.type?.let { item.put("type", it) }
            r.tmdbId?.let { item.put("tmdbId", it) }
            r.rating?.let { item.put("rating", it) }
            r.date?.let { item.put("date", it) }
            r.season?.let { item.put("season", it) }
            r.episode?.let { item.put("episode", it) }
            if (r.favorite) item.put("favorite", true)
            array.put(item)
        }
        return JSONObject().put("app", "reelog-external-import").put("records", array).toString()
    }

    fun decode(encoded: String): List<ExternalImportRecord> {
        val array = JSONObject(encoded).getJSONArray("records")
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            ExternalImportRecord(o.optString("title"), o.optInt("year").takeIf { o.has("year") },
                o.optString("type").takeIf { o.has("type") }, o.optInt("tmdbId").takeIf { o.has("tmdbId") },
                o.optBoolean("watched"), o.optBoolean("watchlist"), o.optInt("rating").takeIf { o.has("rating") },
                o.optString("date").takeIf { o.has("date") }, o.optInt("season").takeIf { o.has("season") },
                o.optInt("episode").takeIf { o.has("episode") }, o.optBoolean("favorite"))
        }
    }
    private fun JSONObjectOrArray(raw: String): Any =
        if (raw.startsWith("[")) JSONArray(raw) else JSONObject(raw)

    private fun parseCsv(fileName: String, raw: String): List<ExternalImportRecord> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        val firstLine = raw.substringBefore('\n')
        val delimiter = listOf(',', ';', '\t').maxBy { firstLine.count { c -> c == it } }
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < raw.length && raw[i + 1] == '"') { field.append('"'); i++ }
                    else quoted = false
                } else field.append(ch)
            } else when (ch) {
                '"' -> quoted = true
                delimiter -> { row.add(field.toString()); field.setLength(0) }
                '\n', '\r' -> {
                    if (ch == '\r' && i + 1 < raw.length && raw[i + 1] == '\n') i++
                    row.add(field.toString()); field.setLength(0)
                    if (row.any { it.isNotBlank() }) rows.add(row)
                    row = mutableListOf()
                }
                else -> field.append(ch)
            }
            i++
        }
        require(!quoted) { "El CSV contiene un campo entre comillas sin cerrar." }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        if (rows.size < 2) return emptyList()
        val headers = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        fun col(vararg names: String): Int = names.firstNotNullOfOrNull { name ->
            headers.indexOf(name).takeIf { it >= 0 }
        } ?: -1
        fun get(values: List<String>, index: Int): String = if (index in values.indices) values[index].trim() else ""
        val titleIndex = col("name", "title", "original title", "show", "series", "movie", "series_name", "tv_show_name", "show_name", "movie_title", "title name", "show title", "series title", "movie name", "media title")
        val yearIndex = col("year", "release year", "first_air_year")
        val ratingIndex = col("rating", "your rating", "my rating", "user_rating", "score")
        val dateIndex = col("watched date", "watcheddate", "date watched", "watched_at", "last_watched_at", "last watched date", "date rated", "date")
        val typeIndex = col("title type", "type", "media_type", "kind")
        val tmdbIndex = col("tmdb id", "tmdb", "tmdb_id", "tmdbid")
        val seasonIndex = col("season", "season_number", "episode_season_number", "season number")
        val episodeIndex = col("episode", "episode_number", "episode number")
        val lastEpisodeIndex = col("last ep watched", "last_ep_watched", "last episode watched", "lastepwatched")
        val statusIndex = col("status", "list", "list_name", "watch_status", "watchlist status", "state", "watched", "completed", "is_watched", "viewed")
        val watchlistIndex = col("watchlist", "in_watchlist")
        val favoriteIndex = col("favorite", "is_favorite", "favourite", "is_favourite", "fav")
        val letterboxd = headers.contains("letterboxd uri")
        val imdb = headers.contains("const") && (headers.contains("title type") || headers.contains("your rating"))
        if (titleIndex < 0 && tmdbIndex < 0) return emptyList()
        return rows.drop(1).mapNotNull { values ->
            val title = get(values, titleIndex)
            val tmdb = get(values, tmdbIndex).filter(Char::isDigit).toIntOrNull()
            if (title.isBlank() && tmdb == null) return@mapNotNull null
            val ratingRaw = get(values, ratingIndex).toDoubleOrNull()
            val rating = ratingRaw?.takeIf { it > 0 }?.let { (if (it > 5) it / 2.0 else it).let { kotlin.math.floor(it + 0.5).toInt().coerceIn(1, 5) } }
            val status = get(values, statusIndex).ifBlank { get(values, watchlistIndex) }
                .lowercase(Locale.ROOT).replace(' ', '_').replace('-', '_')
            val watchlistFlag = get(values, watchlistIndex).lowercase(Locale.ROOT) in
                setOf("true", "1", "yes", "y")
            val explicitlyWatched = status in setOf("true", "1", "yes", "y", "watched", "completed", "complete", "finished", "viewed", "done", "visto", "vista", "si", "sí")
            val explicitlyUnwatched = status in setOf("false", "0", "no", "n", "unwatched", "pending", "planned", "plantowatch", "plan_to_watch", "watchlist", "por ver")
            val explicitlyWatchlist = status in setOf("pending", "planned", "plantowatch", "plan_to_watch", "watchlist", "por ver")
            val fileWatchlist = fileName.contains("watchlist") || fileName.contains("watch_list")
            val isWatchlist = explicitlyWatchlist || watchlistFlag || (letterboxd && fileWatchlist) || (imdb && fileWatchlist && rating == null) ||
                (!letterboxd && !imdb && fileWatchlist && rating == null) ||
                status.contains("watchlist") || status.contains("pending") || status.contains("plan to watch") || status.contains("pendiente")
            val typeText = get(values, typeIndex).lowercase(Locale.ROOT)
            val type = when {
                typeText.contains("movie") || typeText.contains("film") -> "movie"
                typeText.contains("series") || typeText.contains("tv") || typeText.contains("show") || typeText.contains("anime") -> "tv"
                seasonIndex >= 0 || episodeIndex >= 0 || headers.any { it.startsWith("tv_show") || it == "series_name" } -> "tv"
                else -> if (fileName.contains("series") || fileName.contains("show")) "tv" else "movie"
            }
            val rawDate = get(values, dateIndex)
            val date = if (fileName.contains("simkl")) normalizeMonthFirstDate(rawDate) ?: normalizeDate(rawDate)
                else normalizeDate(rawDate)
            val lastEpisode = Regex("(?i)^\\s*S?(\\d{1,2})\\s*[xEe]\\s*(\\d{1,3})\\s*$")
                .find(get(values, lastEpisodeIndex))
            val season = get(values, seasonIndex).toIntOrNull() ?: lastEpisode?.groupValues?.get(1)?.toIntOrNull()
            val episode = get(values, episodeIndex).toIntOrNull() ?: lastEpisode?.groupValues?.get(2)?.toIntOrNull()
            val favorite = get(values, favoriteIndex).lowercase(Locale.ROOT) in
                setOf("true", "1", "yes", "y", "favorite", "favourite", "si", "sí")
            ExternalImportRecord(title, get(values, yearIndex).take(4).toIntOrNull(), type, tmdb,
                watched = !isWatchlist && !explicitlyUnwatched &&
                    (explicitlyWatched || (season != null && episode != null) || letterboxd || imdb ||
                        status.contains("watched") || status.contains("completed") ||
                        (date != null && status !in setOf("watching", "hold", "on_hold", "dropped")) || rating != null),
                watchlist = isWatchlist, rating = rating, date = date, season = season, episode = episode,
                favorite = favorite)
        }
    }

    private fun parseJson(fileName: String, value: Any): List<ExternalImportRecord> {
        val root = value as? JSONObject
        val sources: List<Pair<String, JSONArray>> = when (value) {
            is JSONArray -> listOf(fileName to value)
            is JSONObject -> {
                // Simkl's ZIP backup can place movies, shows and anime in separate
                // top-level arrays. SeriesGuide exports shows and movies separately.
                val categories = listOf("movies", "shows", "anime", "tv", "series").mapNotNull { key ->
                    root?.optJSONArray(key)?.let { key to it }
                }
                if (categories.isNotEmpty()) categories else {
                    val key = listOf(
                        "items", "watchlist", "history", "ratings", "movies_watched",
                        "shows_watched", "tv_shows", "completed", "plantowatch", "movie"
                    ).firstOrNull { root?.optJSONArray(it) != null }
                    val array = key?.let { root?.optJSONArray(it) }
                    if (key != null && array != null) listOf(key to array)
                    else if (root?.has("title") == true || root?.has("name") == true ||
                        root?.has("movie") == true || root?.has("show") == true) {
                        listOf(fileName to JSONArray().put(root))
                    } else emptyList()
                }
            }
            else -> emptyList()
        }
        require(sources.isNotEmpty()) { "El JSON no contiene una lista de películas o series compatible." }

        val result = mutableListOf<ExternalImportRecord>()
        for ((sourceName, array) in sources) {
            val source = sourceName.lowercase(Locale.ROOT)
            val categoryType = when {
                source.contains("movie") -> "movie"
                source.contains("show") || source.contains("series") || source.contains("anime") ||
                    source == "tv" || source.contains("tv_") -> "tv"
                else -> null
            }
            for (i in 0 until array.length()) {
                val entry = array.optJSONObject(i) ?: continue
                val nestedMovie = entry.optJSONObject("movie")
                val nestedShow = entry.optJSONObject("show")
                val obj = nestedMovie ?: nestedShow ?: entry
                val ids = obj.optJSONObject("ids") ?: JSONObject()
                val title = obj.optString("title").ifBlank { obj.optString("name") }
                val tmdb = ids.optInt("tmdb",
                    obj.optInt("tmdb_id", obj.optInt("tmdbId", entry.optInt("tmdb_id", 0))))
                    .takeIf { it > 0 }

                val seasonRows = entry.optJSONArray("seasons") ?: obj.optJSONArray("seasons")
                val rawType = entry.optString("type").ifBlank { obj.optString("type") }.lowercase(Locale.ROOT)
                val animeType = entry.optString("anime_type").ifBlank { obj.optString("anime_type") }
                    .lowercase(Locale.ROOT)
                val type = when {
                    animeType.contains("movie") -> "movie"
                    nestedMovie != null || rawType == "movie" || categoryType == "movie" -> "movie"
                    nestedShow != null || rawType in setOf("show", "tv", "series", "anime") ||
                        seasonRows != null || categoryType == "tv" -> "tv"
                    else -> null
                }

                val status = entry.optString("status").ifBlank { obj.optString("status") }
                    .lowercase(Locale.ROOT).replace(' ', '_').replace('-', '_')
                val statusWatched = status in setOf(
                    "completed", "complete", "watched", "finished", "seen", "done"
                )
                // "watching", "hold" and "dropped" are distinct Simkl states,
                // not entries waiting to be watched.
                val statusWatchlist = status in setOf(
                    "plantowatch", "plan_to_watch", "watchlist", "pending", "planned"
                )
                val rawDate = entry.optString("last_watched_at").ifBlank {
                    entry.optString("watched_at").ifBlank {
                        entry.optString("watchedAt").ifBlank {
                            entry.optString("last_watched_date").ifBlank { obj.optString("last_watched_at") }
                        }
                    }
                }
                val date = normalizeDate(rawDate)
                    ?: epochMillisDate(entry.optLong("last_watched_ms", obj.optLong("last_watched_ms", 0L)))
                val ratingValue = when {
                    entry.has("rating") -> entry.optDouble("rating")
                    entry.has("user_rating") -> entry.optDouble("user_rating")
                    entry.has("rating_user") -> entry.optDouble("rating_user")
                    obj.has("rating") -> obj.optDouble("rating")
                    obj.has("user_rating") -> obj.optDouble("user_rating")
                    obj.has("rating_user") -> obj.optDouble("rating_user")
                    else -> 0.0
                }
                val rating = ratingValue.takeIf { it > 0 }?.let {
                    (if (it > 5) it / 2.0 else it).let { kotlin.math.floor(it + 0.5).toInt().coerceIn(1, 5) }
                }
                val favorite = entry.optBoolean("favorite",
                    entry.optBoolean("is_favorite", obj.optBoolean("favorite", obj.optBoolean("is_favorite", false))))
                val inWatchlist = entry.optBoolean("in_watchlist",
                    obj.optBoolean("in_watchlist", obj.optBoolean("watchlist", false)))
                val watchlist = statusWatchlist || inWatchlist || source.contains("watchlist")

                val plays = entry.optInt("plays", obj.optInt("plays", 0))
                val explicitWatched = entry.optBoolean("watched", obj.optBoolean("watched", false))
                val hasEpisodeRows = seasonRows != null
                val nonCompletedStatus = status in setOf("watching", "hold", "on_hold", "dropped")
                val watched = !watchlist && entry.optJSONObject("episode") == null &&
                    (explicitWatched || statusWatched || plays > 0 ||
                        (!hasEpisodeRows && date != null && !nonCompletedStatus))
                val releaseDate = obj.optString("release_date").ifBlank { obj.optString("date") }
                val releasedMillis = obj.optLong("released_utc_ms", 0L)
                val year = obj.optString("year").take(4).toIntOrNull()
                    ?: releaseDate.take(4).toIntOrNull()
                    ?: epochMillisDate(releasedMillis)?.take(4)?.toIntOrNull()

                if (title.isNotBlank() || tmdb != null) {
                    // A SeriesGuide show with per-episode data must not be marked
                    // fully watched just because it has a rating or last-updated date.
                    val hasLibraryData = watched || watchlist || favorite || rating != null || inWatchlist
                    if (hasLibraryData) {
                        result.add(ExternalImportRecord(
                            title = title.ifBlank { "TMDB $tmdb" },
                            year = year,
                            type = type,
                            tmdbId = tmdb,
                            watched = watched,
                            watchlist = watchlist,
                            rating = rating,
                            date = date,
                            favorite = favorite
                        ))
                    }
                }

                val episodeObject = entry.optJSONObject("episode")
                if (episodeObject != null && nestedShow != null) {
                    val season = episodeObject.optInt("season")
                    val number = episodeObject.optInt("number")
                    val episodeDate = normalizeDate(episodeObject.optString("last_watched_at")
                        .ifBlank { episodeObject.optString("watched_at") }) ?: date
                    if (season > 0 && number > 0) result.add(ExternalImportRecord(
                        title = title, type = "tv", tmdbId = tmdb, watched = true,
                        date = episodeDate, season = season, episode = number
                    ))
                }

                if (seasonRows != null) {
                    for (seasonIndex in 0 until seasonRows.length()) {
                        val seasonObj = seasonRows.optJSONObject(seasonIndex) ?: continue
                        val season = seasonObj.optInt("season",
                            seasonObj.optInt("number", seasonObj.optInt("season_number", 0)))
                        val episodes = seasonObj.optJSONArray("episodes") ?: continue
                        for (episodeIndex in 0 until episodes.length()) {
                            val episodeObj = episodes.optJSONObject(episodeIndex) ?: continue
                            val number = episodeObj.optInt("episode",
                                episodeObj.optInt("number", episodeObj.optInt("episode_number", 0)))
                            val episodeDate = normalizeDate(episodeObj.optString("last_watched_at")
                                .ifBlank { episodeObj.optString("watched_at") })
                                ?: epochMillisDate(episodeObj.optLong("last_watched_ms", 0L))
                            val episodeWatched = if (episodeObj.has("watched")) {
                                episodeObj.optBoolean("watched")
                            } else {
                                episodeDate != null
                            }
                            if (season > 0 && number > 0 && episodeWatched) {
                                result.add(ExternalImportRecord(
                                    title = title, type = "tv", tmdbId = tmdb, watched = true,
                                    date = episodeDate, season = season, episode = number
                                ))
                            }
                        }
                    }
                }
            }
        }
        return result
    }

    private fun epochMillisDate(value: Long): String? {
        if (value <= 0L) return null
        return runCatching {
            java.time.Instant.ofEpochMilli(value).atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
        }.getOrNull()
    }

    /** Simkl CSV exports use month-first WatchedDate values, unlike the usual day-first locale format. */
    private fun normalizeMonthFirstDate(raw: String): String? {
        val value = raw.trim()
        val match = Regex("^(\\d{1,2})[-/](\\d{1,2})[-/](\\d{4})").find(value) ?: return null
        return runCatching {
            LocalDate.of(match.groupValues[3].toInt(), match.groupValues[1].toInt(), match.groupValues[2].toInt()).toString()
        }.getOrNull()
    }

    private fun normalizeDate(raw: String): String? {
        val value = raw.trim()
        if (value.isBlank()) return null
        val iso = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(value)
        if (iso != null) return runCatching { LocalDate.parse(iso.value).toString() }.getOrNull()
        val dmy = Regex("^(\\d{1,2})[/. -](\\d{1,2})[/. -](\\d{4})").find(value)
        if (dmy != null) return runCatching {
            LocalDate.of(dmy.groupValues[3].toInt(), dmy.groupValues[2].toInt(), dmy.groupValues[1].toInt()).toString()
        }.getOrNull()
        return null
    }
}
