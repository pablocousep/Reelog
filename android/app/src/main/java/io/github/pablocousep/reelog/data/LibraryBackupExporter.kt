package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/**
 * Lossless export of a selected subset of library titles.
 * Preferences and home layout are intentionally omitted; full backups still include them.
 * Custom lists are included only when every list member is selected, avoiding accidental
 * replacement of a larger existing list when the partial backup is imported.
 */
object LibraryBackupExporter {
    private val validKey = Regex("[mt]\\d+")

    fun selectedBackup(
        source: JSONObject,
        selectedKeys: Set<String>,
        exportedAt: String = Instant.now().toString()
    ): String {
        require(selectedKeys.isNotEmpty()) { "Selecciona al menos un título." }
        require(selectedKeys.size <= 5000 && selectedKeys.all { validKey.matches(it) }) {
            "La selección contiene títulos no válidos o supera el límite de 5.000."
        }
        val selected = selectedKeys.toSet()
        val payload = JSONObject()

        listOf("watchlist", "watched", "favorites").forEach { field ->
            val input = source.optJSONArray(field) ?: JSONArray()
            val output = JSONArray()
            for (index in 0 until input.length()) {
                val key = input.optString(index)
                if (key in selected) output.put(key)
            }
            payload.put(field, output)
        }

        listOf("watchedAt", "ratings", "items", "eps", "epv").forEach { field ->
            payload.put(field, selectedObject(source.optJSONObject(field), selected))
        }

        val diary = source.optJSONArray("diary") ?: JSONArray()
        val selectedDiary = JSONArray()
        for (index in 0 until diary.length()) {
            val entry = diary.optJSONObject(index) ?: continue
            if (entry.optString("k") in selected) selectedDiary.put(JSONObject(entry.toString()))
        }
        payload.put("diary", selectedDiary)

        val activity = source.optJSONArray("activity") ?: JSONArray()
        val selectedActivity = JSONArray()
        for (index in 0 until activity.length()) {
            val entry = activity.optJSONObject(index) ?: continue
            if (entry.optString("k") in selected) selectedActivity.put(JSONObject(entry.toString()))
        }
        payload.put("activity", selectedActivity)

        val lists = source.optJSONArray("lists") ?: JSONArray()
        val selectedLists = JSONArray()
        for (index in 0 until lists.length()) {
            val list = lists.optJSONObject(index) ?: continue
            val members = list.optJSONArray("items") ?: JSONArray()
            val keys = (0 until members.length()).map { members.optString(it) }
            if (keys.isEmpty() || keys.any { it !in selected }) continue
            val copy = JSONObject(list.toString())
            val tiers = copy.optJSONObject("tiers")
            if (tiers != null) {
                val filteredTiers = JSONObject()
                tiers.keys().forEach { key -> if (key in selected) filteredTiers.put(key, tiers.get(key)) }
                copy.put("tiers", filteredTiers)
            }
            selectedLists.put(copy)
        }
        payload.put("lists", selectedLists)

        return JSONObject()
            .put("app", "reelog")
            .put("version", 5)
            .put("exported", exportedAt)
            .put("data", payload)
            .toString(2)
    }

    private fun selectedObject(source: JSONObject?, selected: Set<String>): JSONObject {
        val result = JSONObject()
        if (source == null) return result
        selected.forEach { key -> if (source.has(key)) result.put(key, source.get(key)) }
        return result
    }
}
