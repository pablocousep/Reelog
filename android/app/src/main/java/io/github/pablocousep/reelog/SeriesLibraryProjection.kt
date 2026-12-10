package io.github.pablocousep.reelog

import org.json.JSONArray
import org.json.JSONObject

data class SeriesLibraryEntry(
    val key: String,
    val title: String,
    val poster: String?,
    val episodeCount: Int,
    val pending: Boolean,
    val watched: Boolean,
    val favorite: Boolean
)

object SeriesLibraryProjection {
    fun entries(data: JSONObject): List<SeriesLibraryEntry> {
        val watchlist = data.optJSONArray("watchlist").stringValues()
        val watched = data.optJSONArray("watched").stringValues()
        val favorites = data.optJSONArray("favorites").stringValues()
        val episodes = data.optJSONObject("eps") ?: JSONObject()
        val items = data.optJSONObject("items") ?: JSONObject()
        // Match the web app: follow a series when it is pending or has episode progress.
        // A favourite/rating alone does not put a series in the "Mis series" screen.
        val keys = (watchlist + episodes.keys().asSequence().filter { episodeCount(episodes, it) > 0 }.toList())
            .filter { it.matches(Regex("t[0-9]+")) }
            .distinct()

        return keys.map { key ->
            val item = items.optJSONObject(key) ?: JSONObject()
            SeriesLibraryEntry(
                key = key,
                title = item.optString("title").ifBlank { key },
                poster = item.optString("poster").takeIf { it.isNotBlank() },
                episodeCount = episodeCount(episodes, key),
                pending = key in watchlist,
                watched = key in watched,
                favorite = key in favorites
            )
        }.sortedWith(
            compareByDescending<SeriesLibraryEntry> { it.episodeCount }
                .thenBy { it.title.lowercase() }
        )
    }

    private fun episodeCount(episodes: JSONObject, key: String): Int =
        when (val progress = episodes.opt(key)) {
            is Number -> progress.toInt().coerceAtLeast(0)
            is JSONObject -> progress.length()
            is JSONArray -> progress.length()
            else -> 0
        }

    private fun JSONArray?.stringValues(): List<String> =
        if (this == null) emptyList()
        else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
}
