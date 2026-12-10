package io.github.pablocousep.reelog.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.YearMonth

class LibraryAnalyticsTest {
    @Test fun aggregatesOnlyPersistedLibraryValues() {
        val data = JSONObject()
            .put("watched", org.json.JSONArray(listOf("m10", "t20", "m10", "invalid")))
            .put("watchlist", org.json.JSONArray(listOf("m30")))
            .put("favorites", org.json.JSONArray(listOf("t20", "m10")))
            .put("ratings", JSONObject().put("m10", 5).put("t20", 3).put("m30", 0))
            .put("eps", JSONObject().put("t20", JSONObject().put("1x1", "2026-12-01").put("1x2", "2026-12-02")))
            .put("diary", org.json.JSONArray()
                .put(JSONObject().put("k", "m10").put("d", "2026-12-02"))
                .put(JSONObject().put("k", "m10").put("d", "2026-12-02"))
                .put(JSONObject().put("k", "t20").put("d", "2026-11-03"))
                .put(JSONObject().put("k", "t20").put("d", "not-a-date")))

        val stats = LibraryAnalytics.from(data, YearMonth.of(2026, 12))

        assertEquals(2, stats.totalWatched)
        assertEquals(1, stats.moviesWatched)
        assertEquals(1, stats.seriesWatched)
        assertEquals(1, stats.watchlist)
        assertEquals(2, stats.favorites)
        assertEquals(2, stats.episodesWatched)
        assertEquals(2, stats.ratedTitles)
        assertEquals(4.0, stats.averageRating!!, 0.001)
        assertEquals(1, stats.ratingDistribution[3])
        assertEquals(1, stats.ratingDistribution[5])
        assertEquals(2, stats.monthly.last().count)
        assertEquals(1, stats.monthly[stats.monthly.lastIndex - 1].count)
        assertEquals(2, stats.activeDays)
        assertEquals(3, stats.diaryEntries)
    }

    @Test fun usesWatchedAtWhenThereAreNoDiaryDates() {
        val data = JSONObject().put("watchedAt",
            JSONObject().put("m10", "2026-11-02").put("t20", "2026-11-02"))
        val stats = LibraryAnalytics.from(data, YearMonth.of(2026, 12))
        assertEquals(1, stats.activeDays)
        assertEquals(2, stats.monthly[stats.monthly.lastIndex - 1].count)
    }

    @Test fun keepsMissingRatingsAndRuntimeHonest() {
        val stats = LibraryAnalytics.from(JSONObject().put("watched", org.json.JSONArray(listOf("m1"))))
        assertNull(stats.averageRating)
        assertEquals(0, stats.episodesWatched)
    }
}
