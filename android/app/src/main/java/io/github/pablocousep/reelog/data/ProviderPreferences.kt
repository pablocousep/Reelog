package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

/** Reelog web-compatible list of the user's preferred Spanish streaming providers. */
object ProviderPreferences {
    fun ids(data: JSONObject): List<Int> {
        val values = data.optJSONObject("prefs")?.optJSONArray("myProv") ?: return emptyList()
        return buildList {
            for (index in 0 until values.length()) {
                val id = values.optInt(index, -1)
                if (id > 0 && id !in this && size < 30) add(id)
            }
        }
    }

    fun jsonArray(ids: List<Int>): JSONArray =
        JSONArray(ids.filter { it > 0 }.distinct().take(30))
}
