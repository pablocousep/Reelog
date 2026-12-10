package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Deterministic three-way merge for Reelog library snapshots.
 *
 * The cloud snapshot is the starting point. Only local values changed relative to the
 * last synced base are applied on top, so cloud-only changes survive. Where both
 * devices changed the same key, the explicit local change wins.
 */
object LibraryMergeEngine {
    /**
     * First-login merge: retain the existing account snapshot on key conflicts while
     * adding everything that was created locally before the user signed in.
     */
    fun mergeGuestIntoAccount(guest: JSONObject, account: JSONObject): JSONObject =
        merge(account, guest, JSONObject())

    fun merge(local: JSONObject, cloud: JSONObject, base: JSONObject): JSONObject {
        val result = JSONObject(cloud.toString())

        // Sets merge as deltas: local additions/removals are applied to the cloud set.
        listOf("watchlist", "watched", "favorites").forEach { key ->
            val baseSet = base.optJSONArray(key).asStringSet()
            val localSet = local.optJSONArray(key).asStringSet()
            val cloudSet = cloud.optJSONArray(key).asStringSet()
            (localSet - baseSet).forEach { cloudSet.add(it) }
            (baseSet - localSet).forEach { cloudSet.remove(it) }
            result.put(key, JSONArray(cloudSet))
        }

        // Maps merge by item key. Unchanged local keys retain the cloud's latest value.
        listOf("ratings", "eps", "epv", "watchedAt", "items", "prefs").forEach { key ->
            val baseObject = base.optJSONObject(key) ?: JSONObject()
            val localObject = local.optJSONObject(key) ?: JSONObject()
            val cloudObject = JSONObject(cloud.optJSONObject(key)?.toString() ?: "{}")
            val changedKeys = LinkedHashSet<String>()
            baseObject.keys().forEach { changedKeys.add(it) }
            localObject.keys().forEach { changedKeys.add(it) }
            changedKeys.forEach { itemKey ->
                val before = baseObject.opt(itemKey)?.toString()
                val after = localObject.opt(itemKey)?.toString()
                if (before != after) {
                    if (localObject.has(itemKey)) cloudObject.put(itemKey, localObject.get(itemKey))
                    else cloudObject.remove(itemKey)
                }
            }
            if (cloud.has(key) || local.has(key) || base.has(key)) result.put(key, cloudObject)
        }

        // Diary and custom lists are keyed by stable IDs to merge edits, additions and deletions.
        listOf("lists", "diary").forEach { key ->
            val baseArray = base.optJSONArray(key) ?: JSONArray()
            val localArray = local.optJSONArray(key) ?: JSONArray()
            val cloudArray = cloud.optJSONArray(key) ?: JSONArray()
            val baseMap = jsonArrayById(baseArray)
            val localMap = jsonArrayById(localArray)
            val cloudMap = jsonArrayById(cloudArray)
            baseMap.keys.forEach { id -> if (!localMap.containsKey(id)) cloudMap.remove(id) }
            localMap.forEach { (id, value) ->
                val before = baseMap[id]?.toString()
                if (before != value.toString()) cloudMap[id] = value
            }
            result.put(key, JSONArray(cloudMap.values.toList()))
        }

        // Home layout is an ordered array: apply a local layout only when it changed from base.
        val beforeHome = base.opt("home")?.toString()
        val localHome = local.opt("home")?.toString()
        if (beforeHome != localHome) {
            if (local.has("home")) result.put("home", local.get("home"))
            else result.remove("home")
        }

        // Activity events are append-only and de-duplicated by their stable event tuple.
        val activity = LinkedHashMap<String, JSONObject>()
        listOf(cloud.optJSONArray("activity"), local.optJSONArray("activity")).forEach { array ->
            if (array != null) for (i in 0 until array.length()) {
                val entry = array.optJSONObject(i) ?: continue
                val id = entry.optString("k") + ":" + entry.optString("verb") + ":" + entry.optLong("t")
                activity[id] = entry
            }
        }
        if (cloud.has("activity") || local.has("activity")) {
            val ordered = activity.values.sortedWith(
                compareByDescending<JSONObject> { it.optLong("t") }
                    .thenBy { it.optString("k") }
                    .thenBy { it.optString("verb") }
            ).take(50)
            result.put("activity", JSONArray(ordered))
        }

        normalizeCollections(result)
        return result
    }

    /** Watched membership has precedence over watchlist membership. */
    fun normalizeCollections(data: JSONObject) {
        val watched = data.optJSONArray("watched").asStringSet()
        val watchlist = data.optJSONArray("watchlist").asStringSet()
        watchlist.removeAll(watched)
        data.put("watched", JSONArray(watched))
        data.put("watchlist", JSONArray(watchlist))
    }

    private fun jsonArrayById(array: JSONArray): LinkedHashMap<String, JSONObject> {
        val result = LinkedHashMap<String, JSONObject>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("id")
            if (id.isNotBlank()) result[id] = item
        }
        return result
    }

    private fun JSONArray?.asStringSet(): LinkedHashSet<String> {
        val result = LinkedHashSet<String>()
        if (this != null) for (i in 0 until length()) {
            val value = optString(i)
            if (value.isNotBlank() && value != "null") result.add(value)
        }
        return result
    }
}
