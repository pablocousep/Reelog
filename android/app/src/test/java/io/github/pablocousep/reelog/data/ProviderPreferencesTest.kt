package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ProviderPreferencesTest {
    @Test fun readsOnlyDistinctPositiveProviderIds() {
        val data = JSONObject().put("prefs", JSONObject().put("myProv",
            JSONArray(listOf(8, -1, 8, 119, 0, "invalid", 337))))
        assertEquals(listOf(8, 119, 337), ProviderPreferences.ids(data))
    }

    @Test fun normalizesSavedProviderIdsAndCapsTheList() {
        val input = (1..45).flatMap { listOf(it, it) } + listOf(-2, 0)
        val result = ProviderPreferences.jsonArray(input)
        assertEquals(30, result.length())
        assertEquals(1, result.optInt(0))
        assertEquals(30, result.optInt(29))
    }

    @Test fun missingPreferencesAreAnEmptyList() {
        assertEquals(emptyList<Int>(), ProviderPreferences.ids(JSONObject()))
        assertEquals(emptyList<Int>(), ProviderPreferences.ids(JSONObject().put("prefs", JSONObject())))
    }
}
