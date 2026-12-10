package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure library filtering/sorting over the existing Reelog JSON schema.
 * It does not mutate or normalize stored user data.
 */
object LibraryFilterEngine {
    fun keys(
        data: JSONObject,
        status: String = "Todo",
        query: String = "",
        mediaType: String = "Todo",
        ratingMode: String = "Todas",
        minRating: Int = 1,
        sort: String = "Añadidos"
    ): List<String> {
        require(status in setOf("Todo", "Pendientes", "Vistas", "Favoritos"))
        require(mediaType in setOf("Todo", "Películas", "Series"))
        require(ratingMode in setOf("Todas", "Valoradas", "Sin valorar"))
        require(minRating in 1..5)

        val watchlist = data.optJSONArray("watchlist").stringValues()
        val watched = data.optJSONArray("watched").stringValues()
        val favorites = data.optJSONArray("favorites").stringValues()
        val ratings = data.optJSONObject("ratings") ?: JSONObject()
        val ratingKeys = ratings.keys().asSequence().toList()
        val candidates = (watched + watchlist + favorites + ratingKeys).distinct()
        val items = data.optJSONObject("items") ?: JSONObject()

        val filtered = candidates.filter { key ->
            val title = items.optJSONObject(key)?.optString("title").orEmpty()
            val rating = ratings.optInt(key, 0)
            val matchesStatus = when (status) {
                "Pendientes" -> key in watchlist
                "Vistas" -> key in watched
                "Favoritos" -> key in favorites
                else -> true
            }
            val matchesType = when (mediaType) {
                "Películas" -> key.startsWith("m")
                "Series" -> key.startsWith("t")
                else -> true
            }
            val matchesRating = when (ratingMode) {
                "Valoradas" -> rating in minRating..5
                "Sin valorar" -> rating !in 1..5
                else -> true
            }
            matchesStatus && matchesType && matchesRating &&
                title.contains(query.trim(), ignoreCase = true)
        }

        return when (sort) {
            "Título" -> filtered.sortedBy { items.optJSONObject(it)?.optString("title").orEmpty().lowercase() }
            "Valoración" -> filtered.sortedWith(
                compareByDescending<String> { ratings.optInt(it, 0) }
                    .thenBy { items.optJSONObject(it)?.optString("title").orEmpty().lowercase() }
            )
            "Visionado" -> {
                val latestDates = mutableMapOf<String, String>()
                val diary = data.optJSONArray("diary") ?: JSONArray()
                for (i in 0 until diary.length()) {
                    val entry = diary.optJSONObject(i) ?: continue
                    val key = entry.optString("k")
                    val date = entry.optString("d")
                    if (key.isNotBlank() && date > latestDates[key].orEmpty()) latestDates[key] = date
                }
                val watchedAt = data.optJSONObject("watchedAt") ?: JSONObject()
                filtered.sortedWith(
                    compareByDescending<String> { latestDates[it] ?: watchedAt.optString(it) }
                        .thenBy { items.optJSONObject(it)?.optString("title").orEmpty().lowercase() }
                )
            }
            else -> filtered
        }
    }

    private fun JSONArray?.stringValues(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
}
