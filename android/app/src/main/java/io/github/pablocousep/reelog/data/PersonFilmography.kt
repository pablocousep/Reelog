package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

data class PersonFilmographyCredit(
    val media: MediaTitle,
    val role: String
)

/** Normalizes TMDB combined credits for the cast and directing tabs in the person sheet. */
object PersonFilmography {
    fun acting(rows: JSONArray?): List<PersonFilmographyCredit> = parse(rows, crew = false)

    fun directing(rows: JSONArray?): List<PersonFilmographyCredit> = parse(rows, crew = true)

    private fun parse(rows: JSONArray?, crew: Boolean): List<PersonFilmographyCredit> {
        if (rows == null) return emptyList()
        val unique = linkedMapOf<String, PersonFilmographyCredit>()
        for (index in 0 until rows.length()) {
            val row = rows.optJSONObject(index) ?: continue
            val type = when (row.optString("media_type")) {
                "movie" -> "movie"
                "tv" -> "tv"
                else -> continue
            }
            if (crew && row.optString("job") !in setOf("Director", "Creator") &&
                row.optString("department") != "Directing") continue
            val id = row.optInt("id")
            if (id <= 0) continue
            if (type == "tv") {
                val genres = row.optJSONArray("genre_ids") ?: JSONArray()
                if ((0 until genres.length()).any { genres.optInt(it) in setOf(10763, 10767) }) continue
            }
            val title = row.optString(if (type == "tv") "name" else "title")
                .ifBlank { row.optString(if (type == "tv") "original_name" else "original_title") }
            val poster = row.optString("poster_path").takeIf { it.isNotBlank() && it != "null" } ?: continue
            if (title.isBlank()) continue
            val media = MediaTitle(
                id = id,
                type = type,
                title = title,
                overview = row.optString("overview"),
                posterPath = poster,
                backdropPath = row.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" },
                releaseDate = row.optString(if (type == "tv") "first_air_date" else "release_date"),
                rating = row.optDouble("vote_average"),
                popularity = row.optDouble("popularity")
            )
            val role = if (crew) {
                row.optString("job").ifBlank { row.optString("department").ifBlank { "Equipo" } }
            } else row.optString("character").ifBlank { "Reparto" }
            val credit = PersonFilmographyCredit(media, role)
            val previous = unique[media.key]
            if (previous == null || media.popularity > previous.media.popularity) {
                unique[media.key] = credit
            }
        }
        return unique.values.sortedWith(
            compareByDescending<PersonFilmographyCredit> { it.media.popularity }
                .thenByDescending { it.media.rating }
                .thenBy { it.media.title.lowercase() }
        ).take(30)
    }
}
