package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBackupExporterTest {
    @Test fun exportsOnlySelectedMembershipAndTitleMaps() {
        val source = JSONObject()
            .put("watched", JSONArray(listOf("m1", "m2")))
            .put("watchlist", JSONArray(listOf("t3")))
            .put("favorites", JSONArray(listOf("m1", "t3")))
            .put("ratings", JSONObject().put("m1", 5).put("m2", 3).put("t3", 4))
            .put("items", JSONObject().put("m1", JSONObject().put("title", "Arrival"))
                .put("m2", JSONObject().put("title", "Dune")).put("t3", JSONObject().put("title", "Severance")))
            .put("eps", JSONObject().put("t3", JSONObject().put("1x1", "2026-01-01")))
            .put("diary", JSONArray()
                .put(JSONObject().put("id", "v1").put("k", "m1").put("d", "2026-01-01"))
                .put(JSONObject().put("id", "v2").put("k", "m2").put("d", "2026-01-02")))
            .put("prefs", JSONObject().put("spoil", true))
            .put("home", JSONArray().put(JSONObject().put("id", "hero").put("on", true)))

        val root = JSONObject(LibraryBackupExporter.selectedBackup(source, setOf("m1", "t3"), "2026-12-10T00:00:00Z"))
        val data = root.getJSONObject("data")
        assertEquals("reelog", root.getString("app"))
        assertEquals(5, root.getInt("version"))
        assertEquals(setOf("m1"), data.getJSONArray("watched").toStringSet())
        assertEquals(setOf("t3"), data.getJSONArray("watchlist").toStringSet())
        assertEquals(setOf("m1", "t3"), data.getJSONArray("favorites").toStringSet())
        assertEquals(setOf("m1", "t3"), data.getJSONObject("ratings").keys().asSequence().toSet())
        assertEquals(setOf("m1", "t3"), data.getJSONObject("items").keys().asSequence().toSet())
        assertEquals(1, data.getJSONArray("diary").length())
        assertFalse(data.has("prefs"))
        assertFalse(data.has("home"))
    }

    @Test fun doesNotExportAnIncompleteCustomList() {
        val source = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("name", "Favoritas")
                .put("items", JSONArray(listOf("m1", "m2")))
                .put("kind", "tier").put("tiers", JSONObject().put("m1", "S").put("m2", "A"))
        ))
        val root = JSONObject(LibraryBackupExporter.selectedBackup(source, setOf("m1")))
        assertEquals(0, root.getJSONObject("data").getJSONArray("lists").length())
    }

    @Test fun includesAListOnlyWhenItsCompleteMembershipIsSelected() {
        val source = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("name", "Favoritas")
                .put("items", JSONArray(listOf("m1", "m2")))
                .put("kind", "tier").put("tiers", JSONObject().put("m1", "S").put("m2", "A"))
        ))
        val root = JSONObject(LibraryBackupExporter.selectedBackup(source, setOf("m1", "m2")))
        val list = root.getJSONObject("data").getJSONArray("lists").getJSONObject(0)
        assertEquals("S", list.getJSONObject("tiers").getString("m1"))
        assertEquals("A", list.getJSONObject("tiers").getString("m2"))
    }

    @Test fun rejectsEmptyAndInvalidSelections() {
        val source = JSONObject()
        assertFalse(runCatching { LibraryBackupExporter.selectedBackup(source, emptySet()) }.isSuccess)
        assertFalse(runCatching { LibraryBackupExporter.selectedBackup(source, setOf("not-a-key")) }.isSuccess)
    }

    private fun JSONArray.toStringSet(): Set<String> =
        (0 until length()).map { getString(it) }.toSet()
}
