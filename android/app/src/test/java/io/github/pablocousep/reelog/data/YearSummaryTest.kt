package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class YearSummaryTest {
    @Test
    fun aggregatesDiaryEpisodesRewatchesAndMonthlyActivity() {
        val data = JSONObject()
            .put("diary", JSONArray()
                .put(JSONObject().put("id", "v1").put("k", "m1").put("d", "2025-01-03").put("r", 5))
                .put(JSONObject().put("id", "v2").put("k", "m1").put("d", "2025-05-04").put("r", 4))
                .put(JSONObject().put("id", "v3").put("k", "m2").put("d", "2025-12-10").put("r", 0))
                .put(JSONObject().put("id", "v4").put("k", "m2").put("d", "2024-12-31").put("r", 5)))
            .put("eps", JSONObject()
                .put("t10", JSONObject().put("1x1", "2025-01-05").put("1x2", "2025-01-12"))
                .put("t20", JSONObject().put("1x1", "2025-05-12").put("1x2", "bad-date")))
            .put("items", JSONObject()
                .put("m1", JSONObject().put("title", "Arrival").put("poster", "/arrival.jpg")
                    .put("rtMin", 116).put("genres", JSONArray(listOf("Drama", "Sci-Fi"))))
                .put("m2", JSONObject().put("title", "Dune").put("runtime", 155))
                .put("t10", JSONObject().put("title", "Severance").put("epRun", 50)
                    .put("genres", JSONArray(listOf("Drama"))))
                .put("t20", JSONObject().put("title", "Dark").put("epRun", 55)))
            .put("ratings", JSONObject().put("m2", 4))

        val summary = YearSummary.from(data, 2025)

        assertEquals(3, summary.movieEntries)
        assertEquals(2, summary.uniqueMovies)
        assertEquals(1, summary.rewatches)
        assertEquals(3, summary.episodes)
        assertEquals(2, summary.seriesCount)
        assertEquals(listOf(3, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 1), summary.monthly)
        assertEquals("Severance", summary.topSeries.first().title)
        assertEquals(listOf("Arrival", "Dune"), summary.bestMovies.map { it.title })
        assertEquals("Arrival", summary.firstMovie?.title)
        assertEquals("Dune", summary.lastMovie?.title)
        assertEquals(listOf("Drama", "Sci-Fi"), summary.topGenres)
        assertEquals(3 * 0 + 116 + 116 + 155 + 50 * 2 + 55, summary.totalMinutes)
    }

    @Test
    fun hidesRuntimeWhenAnyRequiredRuntimeWasNotSaved() {
        val data = JSONObject()
            .put("diary", JSONArray().put(JSONObject().put("k", "m1").put("d", "2025-01-01")))
            .put("items", JSONObject().put("m1", JSONObject().put("title", "Arrival")))
        assertNull(YearSummary.from(data, 2025).totalMinutes)
    }

    @Test
    fun discoversYearsFromDiaryAndEpisodeDates() {
        val data = JSONObject()
            .put("diary", JSONArray().put(JSONObject().put("k", "m1").put("d", "2024-03-01")))
            .put("eps", JSONObject().put("t1", JSONObject().put("1x1", "2022-05-01")))
        assertEquals(listOf(2026, 2024, 2022), YearSummary.availableYears(data, currentYear = 2026))
    }

    @Test
    fun usesWatchedAtForLegacyMoviesWithoutDiaryRows() {
        val data = JSONObject()
            .put("watched", JSONArray(listOf("m1", "m2", "t3")))
            .put("watchedAt", JSONObject().put("m1", "2025-04-03").put("m2", "2024-12-31"))
            .put("items", JSONObject()
                .put("m1", JSONObject().put("title", "Arrival"))
                .put("m2", JSONObject().put("title", "Dune")))

        val summary = YearSummary.from(data, 2025)

        assertEquals(1, summary.movieEntries)
        assertEquals(1, summary.uniqueMovies)
        assertEquals("Arrival", summary.firstMovie?.title)
        assertEquals(1, summary.monthly[3])
    }

    @Test
    fun addsLatestWatchedAtWhenTheYearHasOtherDiaryEntriesForThatMovie() {
        val data = JSONObject()
            .put("watched", JSONArray(listOf("m1")))
            .put("watchedAt", JSONObject().put("m1", "2025-03-04"))
            .put("diary", JSONArray().put(JSONObject().put("k", "m1").put("d", "2025-01-03").put("r", 4)))
            .put("items", JSONObject().put("m1", JSONObject().put("title", "Arrival")))

        val summary = YearSummary.from(data, 2025)

        assertEquals(2, summary.movieEntries)
        assertEquals(1, summary.uniqueMovies)
        assertEquals(1, summary.rewatches)
        assertEquals(1, summary.monthly[0])
        assertEquals(1, summary.monthly[2])
    }

    @Test
    fun ignoresInvalidDatesAndUnrelatedMediaKeys() {
        val data = JSONObject()
            .put("diary", JSONArray()
                .put(JSONObject().put("k", "m1").put("d", "2025-02-31"))
                .put(JSONObject().put("k", "t1").put("d", "2025-01-01")))
            .put("eps", JSONObject().put("m8", JSONObject().put("1x1", "2025-01-01")))
        val summary = YearSummary.from(data, 2025)
        assertEquals(0, summary.movieEntries)
        assertEquals(0, summary.episodes)
        assertEquals(0, summary.seriesCount)
    }
}
