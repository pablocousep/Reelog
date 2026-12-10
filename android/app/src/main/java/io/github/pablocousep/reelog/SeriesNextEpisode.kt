package io.github.pablocousep.reelog

import org.json.JSONArray
import org.json.JSONObject

internal data class NextSeriesEpisode(val season: Int, val episode: Int)

/** Finds the next unwatched episode, following the same season order as the web client. */
internal object SeriesNextEpisode {
    fun find(
        seasons: JSONArray?,
        watchedEpisodes: JSONObject,
        lastAiredSeason: Int? = null,
        lastAiredEpisode: Int? = null
    ): NextSeriesEpisode? {
        if (seasons == null) return null
        val hasAirBoundary = lastAiredSeason != null && lastAiredEpisode != null
        for (index in 0 until seasons.length()) {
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
