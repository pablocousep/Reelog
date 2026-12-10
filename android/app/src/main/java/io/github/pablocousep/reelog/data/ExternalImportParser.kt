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
    val episode: Int? = null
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
                o.optInt("episode").takeIf { o.has("episode") })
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
        val dateIndex = col("watched date", "date watched", "watched_at", "last_watched_at", "date rated", "date")
        val typeIndex = col("title type", "type", "media_type", "kind")
        val tmdbIndex = col("tmdb id", "tmdb", "tmdb_id", "tmdbid")
        val seasonIndex = col("season", "season_number", "episode_season_number", "season number")
        val episodeIndex = col("episode", "episode_number", "episode number")
        val statusIndex = col("status", "list", "list_name", "watch_status", "state", "watched", "completed", "is_watched", "viewed")
        val letterboxd = headers.contains("letterboxd uri")
        val imdb = headers.contains("const") && (headers.contains("title type") || headers.contains("your rating"))
        if (titleIndex < 0 && tmdbIndex < 0) return emptyList()
        return rows.drop(1).mapNotNull { values ->
            val title = get(values, titleIndex)
            val tmdb = get(values, tmdbIndex).filter(Char::isDigit).toIntOrNull()
            if (title.isBlank() && tmdb == null) return@mapNotNull null
            val ratingRaw = get(values, ratingIndex).toDoubleOrNull()
            val rating = ratingRaw?.takeIf { it > 0 }?.let { kotlin.math.round(if (it > 5) it / 2.0 else it).toInt().coerceIn(1, 5) }
            val status = get(values, statusIndex).lowercase(Locale.ROOT)
            val explicitlyWatched = status in setOf("true", "1", "yes", "y", "watched", "completed", "complete", "finished", "viewed", "done", "visto", "vista", "si", "sí")
            val explicitlyUnwatched = status in setOf("false", "0", "no", "n", "unwatched", "pending", "planned", "plantowatch", "plan to watch", "watchlist", "por ver")
            val explicitlyWatchlist = status in setOf("pending", "planned", "plantowatch", "plan to watch", "watchlist", "por ver")
            val fileWatchlist = fileName.contains("watchlist") || fileName.contains("watch_list")
            val isWatchlist = explicitlyWatchlist || (letterboxd && fileWatchlist) || (imdb && fileWatchlist && rating == null) ||
                (!letterboxd && !imdb && fileWatchlist && rating == null) ||
                status.contains("watchlist") || status.contains("pending") || status.contains("plan to watch") || status.contains("pendiente")
            val typeText = get(values, typeIndex).lowercase(Locale.ROOT)
            val type = when {
                typeText.contains("series") || typeText.contains("tv") || typeText.contains("show") -> "tv"
                typeText.contains("movie") || typeText.contains("film") -> "movie"
                seasonIndex >= 0 || episodeIndex >= 0 || headers.any { it.startsWith("tv_show") || it == "series_name" } -> "tv"
                else -> if (fileName.contains("series") || fileName.contains("show")) "tv" else "movie"
            }
            val date = normalizeDate(get(values, dateIndex))
            val season = get(values, seasonIndex).toIntOrNull()
            val episode = get(values, episodeIndex).toIntOrNull()
            ExternalImportRecord(title, get(values, yearIndex).take(4).toIntOrNull(), type, tmdb,
                watched = !isWatchlist && !explicitlyUnwatched && (explicitlyWatched || (season != null && episode != null) || letterboxd || imdb || status.contains("watched") || status.contains("completed") || date != null || rating != null),
                watchlist = isWatchlist, rating = rating, date = date, season = season, episode = episode)
        }
    }

    private fun parseJson(fileName: String, value: Any): List<ExternalImportRecord> {
        val root = value as? JSONObject
        val array = when (value) {
            is JSONArray -> value
            is JSONObject -> root?.optJSONArray("items") ?: root?.optJSONArray("movies")
                ?: root?.optJSONArray("shows") ?: root?.optJSONArray("watchlist")
                ?: root?.optJSONArray("history") ?: root?.optJSONArray("ratings")
                ?: root?.optJSONArray("movies_watched") ?: root?.optJSONArray("shows_watched")
                ?: root?.optJSONArray("tv_shows") ?: root?.optJSONArray("completed")
                ?: root?.optJSONArray("plantowatch") ?: root?.optJSONArray("movie")
            else -> null
        } ?: error("El JSON no contiene una lista de películas o series compatible.")
        val result = mutableListOf<ExternalImportRecord>()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val obj = entry.optJSONObject("movie") ?: entry.optJSONObject("show") ?: entry
            val ids = obj.optJSONObject("ids") ?: JSONObject()
            val title = obj.optString("title").ifBlank { obj.optString("name") }
            val tmdb = ids.optInt("tmdb", obj.optInt("tmdb_id", obj.optInt("tmdbId", 0))).takeIf { it > 0 }
            val type = if (entry.has("show") || entry.has("seasons") || entry.optString("type") == "show") "tv" else
                if (entry.optString("type") == "movie" || fileName.contains("movie")) "movie" else null
            val date = normalizeDate(entry.optString("last_watched_at").ifBlank {
                entry.optString("watched_at").ifBlank {
                    entry.optString("watchedAt").ifBlank { entry.optString("last_watched_date") }
                }
            })
            val status = entry.optString("status").lowercase(Locale.ROOT)
            val statusWatched = status in setOf("completed", "complete", "watched", "finished", "seen", "done")
            val statusWatchlist = status in setOf("plantowatch", "plan_to_watch", "watchlist", "watching", "hold", "dropped")
            val ratingValue = entry.optDouble("rating", entry.optDouble("user_rating", 0.0))
            val rating = ratingValue.takeIf { it > 0 }?.let { kotlin.math.round(if (it > 5) it / 2 else it).toInt().coerceIn(1, 5) }
            if (title.isNotBlank() || tmdb != null) {
                val watchlist = statusWatchlist || fileName.contains("watchlist") || entry.optBoolean("in_watchlist") ||
                    (!entry.optBoolean("watched") && entry.optInt("plays") == 0 && fileName.contains("watchlist"))
                result.add(ExternalImportRecord(title.ifBlank { "TMDB $tmdb" },
                    obj.optString("year").take(4).toIntOrNull() ?: obj.optString("release_date").take(4).toIntOrNull(),
                    type, tmdb, watched = !watchlist && entry.optJSONObject("episode") == null &&
                        (entry.optBoolean("watched") || statusWatched || entry.optInt("plays") > 0 || date != null || rating != null),
                    watchlist = watchlist, rating = rating, date = date))
            }
            val episodeObject = entry.optJSONObject("episode")
            if (episodeObject != null && entry.optJSONObject("show") != null) {
                val season = episodeObject.optInt("season")
                val number = episodeObject.optInt("number")
                if (season > 0 && number > 0) result.add(ExternalImportRecord(title, type = "tv", tmdbId = tmdb,
                    watched = true, date = date, season = season, episode = number))
            }
            val seasons = entry.optJSONArray("seasons")
            if (seasons != null) for (si in 0 until seasons.length()) {
                val seasonObj = seasons.optJSONObject(si) ?: continue
                val season = seasonObj.optInt("number", seasonObj.optInt("season"))
                val episodes = seasonObj.optJSONArray("episodes") ?: continue
                for (ei in 0 until episodes.length()) {
                    val ep = episodes.optJSONObject(ei) ?: continue
                    if (ep.has("watched") && !ep.optBoolean("watched")) continue
                    val number = ep.optInt("number", ep.optInt("episode"))
                    if (season > 0 && number > 0) result.add(ExternalImportRecord(title, type = "tv", tmdbId = tmdb,
                        watched = true, date = normalizeDate(ep.optString("last_watched_at").ifBlank { ep.optString("watched_at") }),
                        season = season, episode = number))
                }
            }
        }
        return result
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
