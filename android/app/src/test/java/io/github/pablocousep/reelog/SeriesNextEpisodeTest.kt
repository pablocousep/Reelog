package io.github.pablocousep.reelog

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SeriesNextEpisodeTest {
    @Test
    fun returnsFirstUnwatchedEpisodeInSeasonOrder() {
        val seasons = JSONArray()
            .put(JSONObject().put("season_number", 1).put("episode_count", 3))
            .put(JSONObject().put("season_number", 2).put("episode_count", 2))
        val progress = JSONObject().put("1x1", "2026-01-01").put("1x2", "2026-01-02")

        assertEquals(NextSeriesEpisode(1, 3), SeriesNextEpisode.find(seasons, progress, lastAiredSeason = 2, lastAiredEpisode = 2))
    }

    @Test
    fun sortsSeasonsNumericallyWhenApiArrayIsOutOfOrder() {
        val seasons = JSONArray()
            .put(JSONObject().put("season_number", 3).put("episode_count", 4))
            .put(JSONObject().put("season_number", 1).put("episode_count", 2))
            .put(JSONObject().put("season_number", 2).put("episode_count", 3))

        assertEquals(NextSeriesEpisode(1, 1), SeriesNextEpisode.find(seasons, JSONObject(), lastAiredSeason = 3, lastAiredEpisode = 4))
    }

    @Test
    fun doesNotSuggestEpisodesWhenTmdbHasNoAiredBoundary() {
        val seasons = JSONArray()
            .put(JSONObject().put("season_number", 1).put("episode_count", 10))

        assertNull(SeriesNextEpisode.find(seasons, JSONObject(), lastAiredSeason = null, lastAiredEpisode = null))
    }

    @Test
    fun stopsAtLastAiredEpisodeInsteadOfMarkingUnairedEpisodes() {
        val seasons = JSONArray()
            .put(JSONObject().put("season_number", 1).put("episode_count", 10))
            .put(JSONObject().put("season_number", 2).put("episode_count", 8))
        val progress = JSONObject().put("1x1", "2026-01-01").put("1x2", "2026-01-02")

        assertNull(SeriesNextEpisode.find(seasons, progress, lastAiredSeason = 1, lastAiredEpisode = 2))
    }

    @Test
    fun advancesIntoTheNextSeasonWhenTheCurrentOneIsComplete() {
        val seasons = JSONArray()
            .put(JSONObject().put("season_number", 1).put("episode_count", 2))
            .put(JSONObject().put("season_number", 2).put("episode_count", 3))
        val progress = JSONObject().put("1x1", "2026-01-01").put("1x2", "2026-01-02")

        assertEquals(
            NextSeriesEpisode(2, 1),
            SeriesNextEpisode.find(seasons, progress, lastAiredSeason = 2, lastAiredEpisode = 1)
        )
    }

    @Test
    fun ignoresInvalidRowsAndReturnsNullWhenEverythingIsWatched() {
        val seasons = JSONArray()
            .put(JSONObject().put("season_number", 0).put("episode_count", 5))
            .put(JSONObject().put("episode_count", 5))
            .put(JSONObject().put("season_number", 1).put("episode_count", 1))
        val progress = JSONObject().put("1x1", "2026-01-01")

        assertNull(SeriesNextEpisode.find(seasons, progress, lastAiredSeason = 1, lastAiredEpisode = 1))
        assertNull(SeriesNextEpisode.find(null, JSONObject(), lastAiredSeason = 1, lastAiredEpisode = 1))
    }

    @Test
    fun doesNotMutateEpisodeProgress() {
        val seasons = JSONArray()
            .put(JSONObject().put("season_number", 1).put("episode_count", 1))
        val progress = JSONObject()
        val before = progress.toString()

        SeriesNextEpisode.find(seasons, progress, lastAiredSeason = 1, lastAiredEpisode = 1)

        assertEquals(before, progress.toString())
    }
}
