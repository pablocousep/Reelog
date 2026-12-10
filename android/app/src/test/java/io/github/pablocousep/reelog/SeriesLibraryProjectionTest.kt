package io.github.pablocousep.reelog

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SeriesLibraryProjectionTest {
    @Test
    fun combinesSeriesFromAllLibrarySectionsAndDeduplicatesThem() {
        val data = JSONObject()
            .put("watchlist", JSONArray(listOf("t10", "m20")))
            .put("watched", JSONArray(listOf("t10", "t11")))
            .put("favorites", JSONArray(listOf("t10", "t12", "m21")))
            .put("eps", JSONObject().put("t13", 3))
            .put("items", JSONObject()
                .put("t10", JSONObject().put("title", "Alpha"))
                .put("t11", JSONObject().put("title", "Beta"))
                .put("t12", JSONObject().put("title", "Gamma"))
                .put("t13", JSONObject().put("title", "Delta")))

        val entries = SeriesLibraryProjection.entries(data)
        assertEquals(setOf("t10", "t13"), entries.map { it.key }.toSet())
        assertEquals(2, entries.size)
        assertTrue(entries.first { it.key == "t10" }.pending)
        assertTrue(entries.first { it.key == "t10" }.watched)
        assertTrue(entries.first { it.key == "t10" }.favorite)
        assertEquals(3, entries.first { it.key == "t13" }.episodeCount)
        assertFalse(entries.any { it.key == "t11" || it.key == "t12" })
        assertFalse(entries.any { it.key.startsWith("m") })
    }

    @Test
    fun supportsLegacyEpisodeMapsAndSortsByCountThenTitle() {
        val data = JSONObject()
            .put("watchlist", JSONArray(listOf("t1", "t2", "t3")))
            .put("eps", JSONObject()
                .put("t1", JSONObject().put("s1e1", true))
                .put("t2", 2)
                .put("t3", JSONArray(listOf("s1e1"))))
            .put("items", JSONObject()
                .put("t1", JSONObject().put("title", "Zeta"))
                .put("t2", JSONObject().put("title", "Beta")))

        val entries = SeriesLibraryProjection.entries(data)
        assertEquals(listOf("t2", "t3", "t1"), entries.map { it.key })
        assertEquals("Zeta", entries.last().title)
        assertEquals(1, entries.last().episodeCount)
    }

    @Test
    fun ignoresMalformedKeysAndDoesNotMutateSourceData() {
        val data = JSONObject().put("watchlist", JSONArray(listOf("tv123", "tbad", "t42")))
        val before = data.toString()
        assertEquals(listOf("t42"), SeriesLibraryProjection.entries(data).map { it.key })
        assertEquals(before, data.toString())
    }
}
