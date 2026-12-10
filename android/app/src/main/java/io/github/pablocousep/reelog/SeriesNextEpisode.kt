package io.github.pablocousep.reelog

import org.json.JSONArray
import org.json.JSONObject

internal data class NextSeriesEpisode(val season: Int, val episode: Int)

/** Finds the next unwatched episode, following numeric season order rather than API array order. */
internal object SeriesNextEpisode {
    fun find(
        seasons: JSONArray?,
        watchedEpisodes: JSONObject,
        lastAiredSeason: Int?,
        lastAiredEpisode: Int?
    ): NextSeriesEpisode? {
        if (seasons == null || lastAiredSeason == null || lastAiredEpisode == null || lastAiredEpisode <= 0) return null
        val hasAirBoundary = true
        val orderedSeasons = (0 until seasons.length()).sortedBy { index ->
            seasons.optJSONObject(index)?.optInt("season_number", Int.MAX_VALUE) ?: Int.MAX_VALUE
        }
        for (index in orderedSeasons) {
            val season = seasons.optJSONObject(index) ?: continue
            val seasonNumber = season.optInt("season_number", -1)
            val episodeCount = season.optInt("episode_count", 0).coerceAtLeast(0)
            if (seasonNumber <= 0 || episodeCount == 0) continue
            for (episodeNumber in 1..episodeCount) {
                if (hasAirBoundary && (
                    seasonNumber > lastAiredSeason!! ||
                        (seasonNumber == lastAiredSeason && episodeNumber > lastAiredEpisode!!)
                    )
                ) return null
                if (!watchedEpisodes.has("${seasonNumber}x${episodeNumber}")) {
                    return NextSeriesEpisode(seasonNumber, episodeNumber)
                }
            }
        }
        return null
    }
}
