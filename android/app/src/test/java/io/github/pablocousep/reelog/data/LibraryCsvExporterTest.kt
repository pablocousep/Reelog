package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCsvExporterTest {
    @Test fun exportsEveryDiaryEntryAndWatchlistItemAsImportableCsv() {
        val items = JSONObject()
            .put("m1", JSONObject().put("title", "Arrival, Redux").put("year", "2016").put("tmdb", 329865))
            .put("t2", JSONObject().put("title", "Severance").put("year", "2022").put("tmdb", 95396))
        val data = JSONObject()
            .put("items", items)
            .put("watched", JSONArray(listOf("m1", "t2")))
            .put("watchlist", JSONArray(listOf("m3")))
            .put("watchedAt", JSONObject().put("t2", "2026-11-01"))
            .put("ratings", JSONObject().put("m1", 5))
            .put("diary", JSONArray()
                .put(JSONObject().put("id", "v1").put("k", "m1").put("d", "2026-12-01").put("r", 5))
                .put(JSONObject().put("id", "v2").put("k", "m1").put("d", "2026-10-01").put("r", 4)))

        val csv = LibraryCsvExporter.diaryCsv(data)
        val rows = ExternalImportParser.parse("reelog-diario.csv", csv)

        assertEquals(4, rows.size)
        assertEquals("Arrival, Redux", rows[0].title)
        assertEquals("movie", rows[0].type)
        assertEquals("2026-12-01", rows[0].date)
        assertEquals(5, rows[0].rating)
        assertEquals(329865, rows[0].tmdbId)
        assertEquals("2026-10-01", rows[1].date)
        assertTrue(rows[3].watchlist)
    }

    @Test fun neutralizesSpreadsheetFormulaPrefixes() {
        val data = JSONObject()
            .put("items", JSONObject().put("m1", JSONObject().put("title", "=HYPERLINK(1)")))
            .put("diary", JSONArray().put(JSONObject().put("id", "v1").put("k", "m1").put("d", "2026-12-01")))
        val csv = LibraryCsvExporter.diaryCsv(data)
        assertTrue(csv.contains("'=HYPERLINK(1)"))
    }
}
