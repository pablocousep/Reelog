package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryImportMergerTest {
    @Test fun importingMultipleDatesPreservesHistoryAndKeepsLatestWatchedAt() {
        var data = JSONObject()
            .put("watched", JSONArray())
            .put("watchlist", JSONArray(listOf("m123")))
        data = DiaryImportMerger.addImportedEvent(data, "m123", "2024-02-01", 4)
        data = DiaryImportMerger.addImportedEvent(data, "m123", "2024-03-01T10:00:00Z", 5)

        val entries = data.optJSONArray("diary")!!
        assertEquals(2, entries.length())
        assertEquals("2024-02-01", entries.optJSONObject(0)?.optString("d"))
        assertEquals("2024-03-01", entries.optJSONObject(1)?.optString("d"))
        assertEquals(4, entries.optJSONObject(0)?.optInt("r"))
        assertEquals(5, entries.optJSONObject(1)?.optInt("r"))
        assertEquals("2024-03-01", data.optJSONObject("watchedAt")?.optString("m123"))
        assertTrue((0 until data.optJSONArray("watched")!!.length()).any {
            data.optJSONArray("watched")!!.optString(it) == "m123"
        })
        assertEquals(0, data.optJSONArray("watchlist")?.length())
    }

    @Test fun repeatedImportOfSameEventDoesNotDuplicateDiaryEntry() {
        val source = JSONObject().put("diary", JSONArray()
            .put(JSONObject().put("id", "v1").put("k", "m123").put("d", "2024-01-01").put("r", 3)))
        val once = DiaryImportMerger.addImportedEvent(source, "m123", "2024-04-01", 5)
        val twice = DiaryImportMerger.addImportedEvent(once, "m123", "2024-04-01", 5)

        assertEquals(2, once.optJSONArray("diary")?.length())
        assertEquals(2, twice.optJSONArray("diary")?.length())
        assertEquals(1, (0 until twice.optJSONArray("diary")!!.length()).count {
            twice.optJSONArray("diary")!!.optJSONObject(it)?.optString("id") == "v-m123-import-2024-04-01-5"
        })
    }

    @Test fun importedEventDoesNotMutateSourceSnapshot() {
        val source = JSONObject().put("diary", JSONArray())
        DiaryImportMerger.addImportedEvent(source, "t42", "2024-01-01", 0)
        assertEquals(0, source.optJSONArray("diary")?.length())
    }
}
