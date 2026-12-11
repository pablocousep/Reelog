package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Adds non-user-editable TMDB metadata to an already tracked title.
 * Missing values never erase data already stored in the user's library.
 */
internal object LibraryMetadataEnricher {
    fun enrich(source: JSONObject, mediaKey: String, details: JSONObject): JSONObject? {
        if (!mediaKey.matches(Regex("[mt]\\d+"))) return null
        val expectedType = if (mediaKey.startsWith("t")) "tv" else "movie"
        val expectedId = mediaKey.drop(1).toIntOrNull() ?: return null
        if (details.optInt("id") != expectedId) return null

        val isTracked =
            contains(source.optJSONArray("watchlist"), mediaKey) ||
            contains(source.optJSONArray("watched"), mediaKey) ||
            contains(source.optJSONArray("favorites"), mediaKey) ||
            source.optJSONObject("eps")?.has(mediaKey) == true ||
            source.optJSONObject("watchedAt")?.has(mediaKey) == true ||
            containsDiary(source.optJSONArray("diary"), mediaKey) ||
            containsCustomList(source.optJSONArray("lists"), mediaKey)
        if (!isTracked) return null

        val itemTitle = details.optString(if (expectedType == "tv") "name" else "title")
            .takeIf { it.isNotBlank() } ?: return null
        val updated = JSONObject(source.toString())
        val items = updated.optJSONObject("items") ?: JSONObject()
        val item = JSONObject(items.optJSONObject(mediaKey)?.toString() ?: "{}")
        item.put("key", mediaKey)
            .put("tmdb", expectedId)
            .put("mt", expectedType)
            .put("id", expectedId)
            .put("type", if (expectedType == "tv") "serie" else "película")
            .put("title", item.optString("title").ifBlank { itemTitle })
            .put("overview", details.optString("overview").ifBlank { item.optString("overview") })

        val posterPath = details.optString("poster_path")
            .takeIf { it.isNotBlank() && it != "null" }
        if (posterPath != null && item.optString("poster").isBlank()) {
            item.put("poster", "https://image.tmdb.org/t/p/w500$posterPath")
        }
        val releaseDate = details.optString(if (expectedType == "tv") "first_air_date" else "release_date")
        if (releaseDate.isNotBlank()) {
            item.put("date", releaseDate)
            item.put("year", releaseDate.take(4))
        }

        val genres = details.optJSONArray("genres")
        if (genres != null) {
            val names = JSONArray()
            for (index in 0 until genres.length()) {
                val name = genres.optJSONObject(index)?.optString("name").orEmpty().trim()
                if (name.isNotBlank()) names.put(name)
            }
            if (names.length() > 0) item.put("genres", names)
        }

        if (expectedType == "movie") {
            val runtime = details.optInt("runtime", 0).takeIf { it in 1..600 }
            if (runtime != null) {
                item.put("rtMin", runtime)
                item.put("runtime", runtime)
            }
        } else {
            val runtimes = details.optJSONArray("episode_run_time")
            val runtime = runtimes?.let { rows ->
                (0 until rows.length()).asSequence().map { rows.optInt(it) }
                    .firstOrNull { it in 1..600 }
            }
            if (runtime != null) item.put("epRun", runtime)
        }

        items.put(mediaKey, item)
        updated.put("items", items)
        return updated
    }

    private fun contains(array: JSONArray?, key: String): Boolean =
        array != null && (0 until array.length()).any { array.optString(it) == key }

    private fun containsDiary(array: JSONArray?, key: String): Boolean =
        array != null && (0 until array.length()).any {
            array.optJSONObject(it)?.optString("k") == key
        }

    private fun containsCustomList(array: JSONArray?, key: String): Boolean =
        array != null && (0 until array.length()).any { index ->
            val members = array.optJSONObject(index)?.optJSONArray("items") ?: return@any false
            contains(members, key)
        }
}
