package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryFilterEngineTest {
    private fun library(): JSONObject {
        val items = JSONObject()
            .put("m1", JSONObject().put("title", "Arrival"))
            .put("m2", JSONObject().put("title", "Dune"))
            .put("t3", JSONObject().put("title", "Severance"))
            .put("t4", JSONObject().put("title", "The Bear"))
        return JSONObject()
            .put("items", items)
            .put("watched", JSONArray(listOf("m1", "t3")))
            .put("watchlist", JSONArray(listOf("m2", "t4")))
            .put("favorites", JSONArray(listOf("m1", "t4")))
            .put("ratings", JSONObject().put("m1", 5).put("m2", 4).put("t3", 2))
            .put("watchedAt", JSONObject().put("m1", "2026-12-01").put("t3", "2026-11-20"))
            .put("diary", JSONArray()
                .put(JSONObject().put("id", "v1").put("k", "m1").put("d", "2026-12-01"))
                .put(JSONObject().put("id", "v2").put("k", "t3").put("d", "2026-11-20")))
    }

    @Test fun filtersByContentTypeAndStatusTogether() {
        assertEquals(listOf("t3"), LibraryFilterEngine.keys(
            library(), status = "Vistas", mediaType = "Series"
        ))
        assertEquals(listOf("m2"), LibraryFilterEngine.keys(
            library(), status = "Pendientes", mediaType = "Películas"
        ))
    }

    @Test fun filtersByValuationAndMinimumScore() {
        assertEquals(listOf("m1", "m2"), LibraryFilterEngine.keys(
            library(), ratingMode = "Valoradas", minRating = 4, sort = "Valoración"
        ))
        assertEquals(listOf("t4"), LibraryFilterEngine.keys(
            library(), ratingMode = "Sin valorar"
        ))
    }

    @Test fun sortsByLatestDiaryDateWithoutChangingStoredValues() {
        val data = library()
        assertEquals(listOf("m1", "t3", "m2", "t4"), LibraryFilterEngine.keys(data, sort = "Visionado"))
        assertEquals(2, data.optJSONArray("diary")?.length())
    }

    @Test fun searchesTitlesWithoutCaseSensitivity() {
        assertEquals(listOf("t3"), LibraryFilterEngine.keys(library(), query = "SEVER"))
    }
}
