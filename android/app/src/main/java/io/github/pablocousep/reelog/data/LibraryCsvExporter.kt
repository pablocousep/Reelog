package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * CSV interchange for viewing history. The full JSON backup remains the lossless format
 * for notes, custom lists, preferences, and the rest of the library state.
 */
object LibraryCsvExporter {
    private data class Row(
        val date: String,
        val title: String,
        val year: String,
        val type: String,
        val status: String,
        val rating: String,
        val tmdbId: String
    )

    fun diaryCsv(data: JSONObject): String {
        val items = data.optJSONObject("items") ?: JSONObject()
        val rows = mutableListOf<Row>()
        val represented = mutableSetOf<String>()
        val diary = data.optJSONArray("diary") ?: JSONArray()

        val diaryEntries = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .sortedByDescending { it.optString("d") }
        diaryEntries.forEach { entry ->
            val key = entry.optString("k")
            if (!key.matches(Regex("[mt]\\d+"))) return@forEach
            val item = items.optJSONObject(key) ?: JSONObject()
            rows += row(
                key = key,
                item = item,
                date = entry.optString("d"),
                status = "watched",
                rating = entry.optInt("r")
            )
            represented.add(key)
        }

        val watched = data.optJSONArray("watched").stringValues()
        val watchedAt = data.optJSONObject("watchedAt") ?: JSONObject()
        watched.filterNot { it in represented }.forEach { key ->
            if (key.matches(Regex("[mt]\\d+"))) {
                rows += row(key, items.optJSONObject(key) ?: JSONObject(),
                    watchedAt.optString(key), "watched", data.optJSONObject("ratings")?.optInt(key) ?: 0)
            }
        }

        val watchlist = data.optJSONArray("watchlist").stringValues()
        watchlist.forEach { key ->
            if (key.matches(Regex("[mt]\\d+"))) {
                rows += row(key, items.optJSONObject(key) ?: JSONObject(), "", "watchlist",
                    data.optJSONObject("ratings")?.optInt(key) ?: 0)
            }
        }

        val header = listOf("Date", "Name", "Year", "Type", "Status", "Rating", "TMDB ID")
        val output = buildString {
            append("\uFEFF")
            append(header.joinToString(",") { csvField(it) })
            rows.forEach { record ->
                append("\r\n")
                append(listOf(
                    record.date, record.title, record.year, record.type, record.status,
                    record.rating, record.tmdbId
                ).joinToString(",") { csvField(it) })
            }
        }
        return output
    }

    private fun row(
        key: String,
        item: JSONObject,
        date: String,
        status: String,
        rating: Int
    ) = Row(
        date = date,
        title = item.optString("title").ifBlank { key },
        year = item.optString("year").ifBlank { item.optString("date").take(4) },
        type = if (key.startsWith("t")) "Series" else "Movie",
        status = status,
        rating = rating.takeIf { it in 1..5 }?.toString().orEmpty(),
        tmdbId = item.optInt("tmdb", item.optInt("id", 0)).takeIf { it > 0 }?.toString().orEmpty()
    )

    private fun csvField(value: String): String {
        val first = value.firstOrNull()
        val safe = if (first == '=' || first == '+' || first == '-' ||
            first == '@' || first == '\t' || first == '\r') "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private fun JSONArray?.stringValues(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
}
