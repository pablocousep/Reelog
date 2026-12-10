package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class YearTitleActivity(
    val key: String,
    val title: String,
    val poster: String?,
    val rating: Int,
    val date: String
)

data class YearSeriesActivity(
    val key: String,
    val title: String,
    val poster: String?,
    val episodes: Int
)

/** Annual recap derived from dated diary and episode-progress entries only. */
data class YearSummary(
    val year: Int,
    val movieEntries: Int,
    val uniqueMovies: Int,
    val rewatches: Int,
    val episodes: Int,
    val seriesCount: Int,
    val monthly: List<Int>,
    val topSeries: List<YearSeriesActivity>,
    val bestMovies: List<YearTitleActivity>,
    val firstMovie: YearTitleActivity?,
    val lastMovie: YearTitleActivity?,
    val topGenres: List<String>,
    val totalMinutes: Int?
) {
    companion object {
        fun availableYears(data: JSONObject, currentYear: Int = LocalDate.now().year): List<Int> {
            val result = linkedSetOf(currentYear)
            val diary = data.optJSONArray("diary")
            if (diary != null) for (index in 0 until diary.length()) {
                val date = parseDate(diary.optJSONObject(index)?.optString("d").orEmpty())
                if (date != null) result.add(date.year)
            }
            val watchedAt = data.optJSONObject("watchedAt")
            val episodes = data.optJSONObject("eps")
            if (episodes != null) {
                val keys = episodes.keys()
                while (keys.hasNext()) {
                    val progress = episodes.optJSONObject(keys.next()) ?: continue
                    val values = progress.keys()
                    while (values.hasNext()) {
                        val date = parseDate(progress.optString(values.next()))
                        if (date != null) result.add(date.year)
                    }
                }
            }
            val watchedAt = data.optJSONObject("watchedAt")
            if (watchedAt != null) {
                val keys = watchedAt.keys()
                while (keys.hasNext()) {
                    val date = parseDate(watchedAt.optString(keys.next()))
                    if (date != null) result.add(date.year)
                }
            }
            return result.sortedDescending()
        }

        fun from(data: JSONObject, year: Int): YearSummary {
            require(year in 1870..2100) { "Año no válido." }
            val items = data.optJSONObject("items") ?: JSONObject()
            val ratings = data.optJSONObject("ratings") ?: JSONObject()
            val diary = data.optJSONArray("diary")
            val movies = mutableListOf<YearTitleActivity>()
            if (diary != null) for (index in 0 until diary.length()) {
                val entry = diary.optJSONObject(index) ?: continue
                val key = entry.optString("k")
                if (!key.matches(Regex("m\\d+"))) continue
                val date = parseDate(entry.optString("d")) ?: continue
                if (date.year != year) continue
                val item = items.optJSONObject(key) ?: continue
                val title = item.optString("title").ifBlank { key }
                val poster = item.optString("poster").takeIf { it.isNotBlank() && it != "null" }
                val rating = (entry.optInt("r").takeIf { it in 1..5 } ?: ratings.optInt(key))
                    .coerceIn(0, 5)
                movies.add(YearTitleActivity(key, title, poster, rating, date.toString()))
            }
            val diaryMovieKeys = movies.mapTo(mutableSetOf()) { it.key }
            val watchedKeys = data.optJSONArray("watched")
            val watchedAt = data.optJSONObject("watchedAt") ?: JSONObject()
            if (watchedKeys != null) for (index in 0 until watchedKeys.length()) {
                val key = watchedKeys.optString(index)
                if (!key.matches(Regex("m\\d+")) || key in diaryMovieKeys) continue
                val date = parseDate(watchedAt.optString(key)) ?: continue
                if (date.year != year) continue
                val item = items.optJSONObject(key) ?: continue
                movies.add(
                    YearTitleActivity(
                        key = key,
                        title = item.optString("title").ifBlank { key },
                        poster = item.optString("poster").takeIf { it.isNotBlank() && it != "null" },
                        rating = ratings.optInt(key).coerceIn(0, 5),
                        date = date.toString()
                    )
                )
                diaryMovieKeys.add(key)
            }
            movies.sortWith(compareBy<YearTitleActivity> { it.date }.thenBy { it.title.lowercase() })

            val episodeCounts = linkedMapOf<String, Int>()
            val episodeDates = mutableListOf<LocalDate>()
            var episodeMinutes = 0
            var completeRuntime = true
            val episodeData = data.optJSONObject("eps")
            if (episodeData != null) {
                val keys = episodeData.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (!key.matches(Regex("t\\d+"))) continue
                    val progress = episodeData.optJSONObject(key) ?: continue
                    val values = progress.keys()
                    var count = 0
                    while (values.hasNext()) {
                        val date = parseDate(progress.optString(values.next())) ?: continue
                        if (date.year == year) {
                            count++
                            episodeDates.add(date)
                        }
                    }
                    if (count > 0) {
                        episodeCounts[key] = count
                        val runtime = itemRuntime(items.optJSONObject(key), "epRun")
                        if (runtime == null) completeRuntime = false else episodeMinutes += runtime * count
                    }
                }
            }

            val monthly = MutableList(12) { 0 }
            movies.forEach { parseDate(it.date)?.let { date -> monthly[date.monthValue - 1]++ } }
            episodeDates.forEach { monthly[it.monthValue - 1]++ }

            val topSeries = episodeCounts.entries.map { (key, count) ->
                val item = items.optJSONObject(key) ?: JSONObject()
                YearSeriesActivity(
                    key = key,
                    title = item.optString("title").ifBlank { key },
                    poster = item.optString("poster").takeIf { it.isNotBlank() && it != "null" },
                    episodes = count
                )
            }.sortedWith(compareByDescending<YearSeriesActivity> { it.episodes }.thenBy { it.title.lowercase() })
                .take(3)

            val bestMovies = movies.asSequence()
                .filter { it.rating >= 4 }
                .sortedByDescending { it.rating }
                .distinctBy { it.key }
                .take(3)
                .toList()

            val movieMinutes = movies.sumOf { entry ->
                val item = items.optJSONObject(entry.key)
                val runtime = itemRuntime(item, "rtMin") ?: itemRuntime(item, "runtime")
                if (runtime == null) {
                    completeRuntime = false
                    0
                } else runtime
            }
            val totalMinutes = if (completeRuntime && (movies.isNotEmpty() || episodeDates.isNotEmpty())) {
                movieMinutes + episodeMinutes
            } else null

            val genreCounts = linkedMapOf<String, Int>()
            movies.forEach { entry ->
                genreNames(items.optJSONObject(entry.key)).forEach { genre ->
                    genreCounts[genre] = (genreCounts[genre] ?: 0) + 1
                }
            }
            episodeCounts.forEach { (key, count) ->
                genreNames(items.optJSONObject(key)).forEach { genre ->
                    genreCounts[genre] = (genreCounts[genre] ?: 0) + (count + 3) / 4
                }
            }

            return YearSummary(
                year = year,
                movieEntries = movies.size,
                uniqueMovies = movies.map { it.key }.distinct().size,
                rewatches = (movies.size - movies.map { it.key }.distinct().size).coerceAtLeast(0),
                episodes = episodeDates.size,
                seriesCount = episodeCounts.size,
                monthly = monthly,
                topSeries = topSeries,
                bestMovies = bestMovies,
                firstMovie = movies.firstOrNull(),
                lastMovie = movies.lastOrNull(),
                topGenres = genreCounts.entries.sortedWith(
                    compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }
                ).take(3).map { it.key },
                totalMinutes = totalMinutes
            )
        }

        private fun parseDate(raw: String): LocalDate? {
            val value = raw.trim().take(10)
            return runCatching { LocalDate.parse(value) }.getOrNull()
        }

        private fun itemRuntime(item: JSONObject?, key: String): Int? =
            item?.optInt(key, 0)?.takeIf { it in 1..600 }

        private fun genreNames(item: JSONObject?): List<String> {
            val genres = item?.optJSONArray("genres") ?: return emptyList()
            return (0 until genres.length()).mapNotNull { index ->
                val value = genres.opt(index)
                when (value) {
                    is String -> value.trim().takeIf { it.isNotBlank() }
                    is JSONObject -> value.optString("name").trim().takeIf { it.isNotBlank() }
                    else -> null
                }
            }.distinct()
        }
    }
}
