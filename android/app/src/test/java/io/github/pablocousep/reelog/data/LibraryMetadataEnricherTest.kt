package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LibraryMetadataEnricherTest {
    @Test
    fun storesMovieRuntimeAndGenreMetadataWithoutOverwritingUserFields() {
        val source = JSONObject()
            .put("watched", JSONArray(listOf("m329865")))
            .put("items", JSONObject().put("m329865",
                JSONObject().put("title", "Arrival (mi título)").put("note", "keep me")))
        val details = JSONObject()
            .put("id", 329865)
            .put("title", "Arrival")
            .put("overview", "A film about language.")
            .put("poster_path", "/arrival.jpg")
            .put("release_date", "2016-11-11")
            .put("runtime", 116)
            .put("genres", JSONArray()
                .put(JSONObject().put("id", 18).put("name", "Drama"))
                .put(JSONObject().put("id", 878).put("name", "Ciencia ficción")))

        val enriched = LibraryMetadataEnricher.enrich(source, "m329865", details)!!

        val item = enriched.optJSONObject("items")!!.optJSONObject("m329865")!!
        assertEquals("Arrival (mi título)", item.optString("title"))
        assertEquals("keep me", item.optString("note"))
        assertEquals(116, item.optInt("rtMin"))
        assertEquals(116, item.optInt("runtime"))
        assertEquals("2016", item.optString("year"))
        assertEquals("https://image.tmdb.org/t/p/w500/arrival.jpg", item.optString("poster"))
        assertEquals(listOf("Drama", "Ciencia ficción"),
            (0 until item.optJSONArray("genres")!!.length()).map { item.optJSONArray("genres")!!.optString(it) })
        assertFalse(source.optJSONObject("items")!!.optJSONObject("m329865")!!.has("runtime"))
    }

    @Test
    fun storesSeriesEpisodeRuntimeAndPreservesExistingPoster() {
        val source = JSONObject()
            .put("eps", JSONObject().put("t95396", JSONObject().put("1x1", "2025-01-02")))
            .put("items", JSONObject().put("t95396",
                JSONObject().put("title", "Severance").put("poster", "local-poster")))
        val details = JSONObject()
            .put("id", 95396)
            .put("name", "Severance")
            .put("first_air_date", "2022-01-01")
            .put("poster_path", "/poster.jpg")
            .put("episode_run_time", JSONArray(listOf(0, 50)))
            .put("genres", JSONArray().put(JSONObject().put("name", "Drama")))

        val enriched = LibraryMetadataEnricher.enrich(source, "t95396", details)!!
        val item = enriched.optJSONObject("items")!!.optJSONObject("t95396")!!

        assertEquals(50, item.optInt("epRun"))
        assertEquals("local-poster", item.optString("poster"))
        assertEquals("Drama", item.optJSONArray("genres")!!.optString(0))
    }

    @Test
    fun ignoresUntrackedTitlesAndMismatchedTmdbIds() {
        val source = JSONObject().put("watched", JSONArray(listOf("m1")))
        val details = JSONObject().put("id", 2).put("title", "Wrong film").put("runtime", 100)

        assertNull(LibraryMetadataEnricher.enrich(source, "m1", details))
        assertNull(LibraryMetadataEnricher.enrich(source, "m2", details))
        assertNull(LibraryMetadataEnricher.enrich(source, "x2", details))
    }

    @Test
    fun recognisesTitlesStoredOnlyInDiaryOrCustomLists() {
        val diaryData = JSONObject()
            .put("diary", JSONArray().put(JSONObject().put("k", "m8").put("d", "2025-01-01")))
        val listData = JSONObject()
            .put("lists", JSONArray().put(JSONObject().put("id", "l1").put("items", JSONArray(listOf("t9")))))
        val movie = JSONObject().put("id", 8).put("title", "Arrival")
        val series = JSONObject().put("id", 9).put("name", "Dark")

        assertNotNull(LibraryMetadataEnricher.enrich(diaryData, "m8", movie))
        assertNotNull(LibraryMetadataEnricher.enrich(listData, "t9", series))
    }
}
