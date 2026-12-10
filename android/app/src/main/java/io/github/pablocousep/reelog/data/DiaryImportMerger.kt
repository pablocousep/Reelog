package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Adds one imported watch event without overwriting earlier entries.
 * Its deterministic ID makes re-importing the same export idempotent.
 */
object DiaryImportMerger {
    fun addImportedEvent(data: JSONObject, mediaKey: String, date: String, rating: Int): JSONObject {
        require(mediaKey.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        require(rating in 0..5) { "Valoración no válida." }
        val cleanDate = runCatching { LocalDate.parse(date.take(10)).toString() }
            .getOrElse { throw IllegalArgumentException("La fecha importada no es válida.") }

        val result = JSONObject(data.toString())
        val diary = result.optJSONArray("diary") ?: JSONArray()
        val eventId = "v-$mediaKey-import-$cleanDate-$rating"
        val existing = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .firstOrNull { it.optString("id") == eventId }

        if (existing != null) {
            existing.put("d", cleanDate).put("r", rating)
        } else {
            diary.put(JSONObject()
                .put("id", eventId)
                .put("k", mediaKey)
                .put("d", cleanDate)
                .put("r", rating)
                .put("note", ""))
        }
        result.put("diary", diary)

        val watched = result.optJSONArray("watched").stringValues()
        watched.add(mediaKey)
        result.put("watched", JSONArray(watched))

        val watchlist = result.optJSONArray("watchlist").stringValues()
        watchlist.remove(mediaKey)
        result.put("watchlist", JSONArray(watchlist))

        val dates = result.optJSONObject("watchedAt") ?: JSONObject()
        val currentDate = dates.optString(mediaKey)
        if (currentDate.isBlank() || cleanDate > currentDate.take(10)) dates.put(mediaKey, cleanDate)
        result.put("watchedAt", dates)
        return result
    }

    private fun JSONArray?.stringValues(): LinkedHashSet<String> {
        val values = LinkedHashSet<String>()
        if (this != null) for (i in 0 until length()) {
            val item = optString(i)
            if (item.isNotBlank() && item != "null") values.add(item)
        }
        return values
    }
}
