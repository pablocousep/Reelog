package io.github.pablocousep.reelog.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MonthActivity(val month: YearMonth, val count: Int) {
    val label: String
        get() = month.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale("es", "ES"))
            .replaceFirstChar { it.uppercase() } + " " + month.year.toString().takeLast(2)
}

/**
 * Analytics are derived only from persisted library data. Runtime and genre totals
 * are intentionally omitted because those fields are not reliably stored locally.
 */
data class LibraryAnalytics(
    val totalWatched: Int,
    val moviesWatched: Int,
    val seriesWatched: Int,
    val watchlist: Int,
    val favorites: Int,
    val episodesWatched: Int,
    val ratedTitles: Int,
    val averageRating: Double?,
    val ratingDistribution: Map<Int, Int>,
    val monthly: List<MonthActivity>,
    val activeDays: Int,
    val diaryEntries: Int
) {
    companion object {
        private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

        fun from(data: JSONObject, now: YearMonth = YearMonth.now(), months: Int = 12): LibraryAnalytics {
            require(months in 1..60) { "El periodo de estadísticas no es válido." }

            val watched = data.optJSONArray("watched")
            val watchedKeys = buildSet {
                if (watched != null) for (i in 0 until watched.length()) {
                    watched.optString(i).takeIf { it.matches(Regex("[mt]\\d+")) }?.let(::add)
                }
            }
            val ratings = data.optJSONObject("ratings")
            val ratingValues = mutableListOf<Int>()
            if (ratings != null) {
                val keys = ratings.keys()
                while (keys.hasNext()) {
                    val value = ratings.optInt(keys.next(), 0)
                    if (value in 1..5) ratingValues.add(value)
                }
            }

            val eps = data.optJSONObject("eps")
            var episodeCount = 0
            if (eps != null) {
                val keys = eps.keys()
                while (keys.hasNext()) episodeCount += eps.optJSONObject(keys.next())?.length() ?: 0
            }

            val diary = data.optJSONArray("diary")
            val diaryDates = mutableListOf<LocalDate>()
            if (diary != null) {
                for (i in 0 until diary.length()) {
                    val raw = diary.optJSONObject(i)?.optString("d").orEmpty().take(10)
                    parseDate(raw)?.let(diaryDates::add)
                }
            }
            if (diaryDates.isEmpty()) {
                val watchedAt = data.optJSONObject("watchedAt")
                if (watchedAt != null) {
                    val keys = watchedAt.keys()
                    while (keys.hasNext()) parseDate(watchedAt.optString(keys.next()).take(10))?.let(diaryDates::add)
                }
            }

            val monthly = (months - 1 downTo 0).map { offset ->
                val month = now.minusMonths(offset.toLong())
                MonthActivity(month, diaryDates.count { YearMonth.from(it) == month })
            }
            val distribution = (1..5).associateWith { score -> ratingValues.count { it == score } }

            return LibraryAnalytics(
                totalWatched = watchedKeys.size,
                moviesWatched = watchedKeys.count { it.startsWith("m") },
                seriesWatched = watchedKeys.count { it.startsWith("t") },
                watchlist = data.optJSONArray("watchlist")?.length() ?: 0,
                favorites = data.optJSONArray("favorites")?.length() ?: 0,
                episodesWatched = episodeCount,
                ratedTitles = ratingValues.size,
                averageRating = ratingValues.takeIf { it.isNotEmpty() }?.average(),
                ratingDistribution = distribution,
                monthly = monthly,
                activeDays = diaryDates.toSet().size,
                diaryEntries = diaryDates.size
            )
        }

        private fun parseDate(value: String): LocalDate? =
            runCatching { LocalDate.parse(value, dateFormatter) }.getOrNull()
    }
}
