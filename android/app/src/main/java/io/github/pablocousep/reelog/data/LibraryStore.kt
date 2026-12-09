package io.github.pablocousep.reelog.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Modelo compatible con las claves que ya usa Reelog web.
 * No modifica ni elimina datos existentes del usuario en la nube.
 */
class LibraryStore(context: Context, private val supabase: SupabaseClient) {
    private val prefs = context.getSharedPreferences("reelog_native_library", Context.MODE_PRIVATE)
    private var revision: Long? = null

    data class Snapshot(
        val watchlist: JSONArray,
        val watched: JSONArray,
        val favorites: JSONArray,
        val lists: JSONArray,
        val ratings: JSONObject,
        val episodes: JSONObject,
        val items: JSONObject
    )

    fun local(): JSONObject = try {
        JSONObject(prefs.getString("library", "{}") ?: "{}")
    } catch (_: Exception) { JSONObject() }

    fun saveLocal(data: JSONObject) {
        prefs.edit().putString("library", data.toString()).putBoolean("dirty", true).apply()
    }

    fun counts(data: JSONObject = local()): Map<String, Int> = mapOf(
        "Pendientes" to data.optJSONArray("watchlist").lengthOrZero(),
        "Vistas" to data.optJSONArray("watched").lengthOrZero(),
        "Favoritos" to data.optJSONArray("favorites").lengthOrZero(),
        "Listas" to data.optJSONArray("lists").lengthOrZero()
    )

    suspend fun sync(): JSONObject = withContext(Dispatchers.IO) {
        val remote = supabase.loadLibrary()
        val cloudData = remote.optJSONObject("data") ?: JSONObject()
        revision = if (remote.isNull("rev")) null else remote.optLong("rev")
        val local = local()
        val dirty = prefs.getBoolean("dirty", false)
        val merged = if (dirty && local.length() > 0) mergeByKey(local, cloudData) else cloudData
        saveLocal(merged)
        revision = supabase.saveLibrary(merged, revision)
        prefs.edit().putBoolean("dirty", false).apply()
        merged
    }

    private fun mergeByKey(local: JSONObject, cloud: JSONObject): JSONObject {
        val result = JSONObject(cloud.toString())
        val arrayKeys = listOf("watchlist", "watched", "favorites")
        for (key in arrayKeys) {
            val merged = LinkedHashSet<String>()
            listOf(cloud.optJSONArray(key), local.optJSONArray(key)).forEach { array ->
                if (array != null) for (i in 0 until array.length()) merged.add(array.optString(i))
            }
            result.put(key, JSONArray(merged.toList()))
        }
        listOf("ratings", "items", "eps", "watchedAt").forEach { key ->
            val obj = JSONObject(cloud.optJSONObject(key)?.toString() ?: "{}")
            val localObj = local.optJSONObject(key)
            if (localObj != null) localObj.keys().forEach { k -> obj.put(k, localObj.get(k)) }
            result.put(key, obj)
        }
        if (local.optJSONArray("lists") != null) result.put("lists", local.getJSONArray("lists"))
        return result
    }

    private fun JSONArray?.lengthOrZero() = this?.length() ?: 0
}
