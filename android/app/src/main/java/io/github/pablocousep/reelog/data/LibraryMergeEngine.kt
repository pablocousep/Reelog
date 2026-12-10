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

        // Diary records are keyed by stable IDs; local edits win only for the same event.
        val baseDiary = jsonArrayById(base.optJSONArray("diary") ?: JSONArray())
        val localDiary = jsonArrayById(local.optJSONArray("diary") ?: JSONArray())
        val cloudDiary = jsonArrayById(cloud.optJSONArray("diary") ?: JSONArray())
        baseDiary.keys.forEach { id -> if (!localDiary.containsKey(id)) cloudDiary.remove(id) }
        localDiary.forEach { (id, value) ->
            if (baseDiary[id]?.toString() != value.toString()) cloudDiary[id] = value
        }
        result.put("diary", JSONArray(cloudDiary.values.toList()))

        // Merge each custom list internally so independent title additions from two
        // devices survive. Local edits still win for the same list field/item.
        val baseLists = jsonArrayById(base.optJSONArray("lists") ?: JSONArray())
        val localLists = jsonArrayById(local.optJSONArray("lists") ?: JSONArray())
        val cloudLists = jsonArrayById(cloud.optJSONArray("lists") ?: JSONArray())
        baseLists.keys.forEach { id -> if (!localLists.containsKey(id)) cloudLists.remove(id) }
        localLists.forEach { (id, localList) ->
            val baseList = baseLists[id]
            val cloudList = cloudLists[id]
            cloudLists[id] = when {
                baseList == null || cloudList == null -> localList
                baseList.toString() == localList.toString() -> cloudList
                else -> mergeCustomList(baseList, localList, cloudList)
            }
        }
        if (base.has("lists") || local.has("lists") || cloud.has("lists")) {
            result.put("lists", JSONArray(cloudLists.values.toList()))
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

    private fun mergeCustomList(base: JSONObject, local: JSONObject, cloud: JSONObject): JSONObject {
        val result = JSONObject(cloud.toString())
        val scalarKeys = LinkedHashSet<String>()
        base.keys().forEach { scalarKeys.add(it) }
        local.keys().forEach { scalarKeys.add(it) }
        scalarKeys.removeAll(setOf("items", "tiers", "id"))
        scalarKeys.forEach { key ->
            if (base.opt(key)?.toString() != local.opt(key)?.toString()) {
                if (local.has(key)) result.put(key, local.get(key)) else result.remove(key)
            }
        }

        val baseItems = base.optJSONArray("items") ?: JSONArray()
        val localItems = local.optJSONArray("items") ?: JSONArray()
        val cloudItems = cloud.optJSONArray("items") ?: JSONArray()
        result.put("items", mergeOrderedItems(baseItems, localItems, cloudItems))

        val baseTiers = base.optJSONObject("tiers") ?: JSONObject()
        val localTiers = local.optJSONObject("tiers") ?: JSONObject()
        val mergedTiers = JSONObject(cloud.optJSONObject("tiers")?.toString() ?: "{}")
        val tierKeys = LinkedHashSet<String>()
        baseTiers.keys().forEach { tierKeys.add(it) }
        localTiers.keys().forEach { tierKeys.add(it) }
        tierKeys.forEach { key ->
            if (baseTiers.opt(key)?.toString() != localTiers.opt(key)?.toString()) {
                if (localTiers.has(key)) mergedTiers.put(key, localTiers.get(key))
                else mergedTiers.remove(key)
            }
        }
        if (base.has("tiers") || local.has("tiers") || cloud.has("tiers")) result.put("tiers", mergedTiers)
        return result
    }

    /**
     * Applies local additions/removals to the cloud order. If both devices reorder
     * existing members, local order wins while cloud-only additions remain at the end.
     */
    private fun mergeOrderedItems(base: JSONArray, local: JSONArray, cloud: JSONArray): JSONArray {
        val baseValues = (0 until base.length()).map { base.optString(it) }.filter { it.isNotBlank() }.distinct()
        val localValues = (0 until local.length()).map { local.optString(it) }.filter { it.isNotBlank() }.distinct()
        val cloudValues = (0 until cloud.length()).map { cloud.optString(it) }.filter { it.isNotBlank() }.distinct()
        val baseSet = baseValues.toSet()
        val localSet = localValues.toSet()
        val merged = cloudValues.filterNot { it in baseSet && it !in localSet }.toMutableList()
        val baseOrderKeptLocally = baseValues.filter { it in localSet }
        val localBaseOrder = localValues.filter { it in baseSet }
        val localReordered = localBaseOrder != baseOrderKeptLocally

        if (localReordered) {
            val cloudOnly = cloudValues.filter { it !in baseSet && it !in localSet }
            val locallyOrderedSurvivors = localValues.filter { it !in baseSet || it in merged }
            return JSONArray((locallyOrderedSurvivors + cloudOnly).distinct())
        }

        localValues.filter { it !in baseSet && it !in merged }.forEach { added ->
            val position = localValues.indexOf(added)
            val previous = localValues.take(position).lastOrNull { it in merged }
            val next = localValues.drop(position + 1).firstOrNull { it in merged }
            val insertion = when {
                previous != null -> merged.indexOf(previous) + 1
                next != null -> merged.indexOf(next)
                else -> merged.size
            }
            merged.add(insertion.coerceIn(0, merged.size), added)
        }
        return JSONArray(merged.distinct())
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
