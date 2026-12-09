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

    fun setMembership(media: MediaTitle, collection: String, enabled: Boolean) {
        val data = local()
        val array = data.optJSONArray(collection) ?: JSONArray()
        val values = (0 until array.length()).map { array.optString(it) }.toMutableSet()
        if (enabled) values.add(media.key) else values.remove(media.key)
        data.put(collection, JSONArray(values.toList()))
        val items = data.optJSONObject("items") ?: JSONObject()
        items.put(media.key, JSONObject()
            .put("key", media.key).put("id", media.id).put("type", if (media.type == "tv") "serie" else "película")
            .put("title", media.title).put("overview", media.overview)
            .put("poster", media.posterUrl ?: "").put("backdrop", media.backdropUrl ?: "")
            .put("date", media.releaseDate).put("rating", media.rating))
        data.put("items", items)
        if (collection == "watched" && enabled) {
            val dates = data.optJSONObject("watchedAt") ?: JSONObject()
            dates.put(media.key, java.time.LocalDate.now().toString())
            data.put("watchedAt", dates)
            val watchlist = data.optJSONArray("watchlist") ?: JSONArray()
            val filtered = (0 until watchlist.length()).map { watchlist.optString(it) }.filter { it != media.key }
            data.put("watchlist", JSONArray(filtered))
        }
        saveLocal(data)
    }

    fun setRating(media: MediaTitle, rating: Int) {
        val data = local()
        val ratings = data.optJSONObject("ratings") ?: JSONObject()
        ratings.put(media.key, rating.coerceIn(1, 10))
        data.put("ratings", ratings)
        saveLocal(data)
    }

    fun createList(name: String) {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Escribe un nombre para la lista." }
        val data = local()
        val lists = data.optJSONArray("lists") ?: JSONArray()
        val id = "l" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        lists.put(JSONObject().put("id", id).put("name", clean).put("items", JSONArray()))
        data.put("lists", lists)
        saveLocal(data)
    }

    fun addToList(listId: String, mediaKey: String) {
        val data = local()
        val lists = data.optJSONArray("lists") ?: JSONArray()
        for (i in 0 until lists.length()) {
            val list = lists.optJSONObject(i) ?: continue
            if (list.optString("id") != listId) continue
            val items = list.optJSONArray("items") ?: JSONArray()
            val keys = (0 until items.length()).map { items.optString(it) }.toMutableSet()
            keys.add(mediaKey)
            list.put("items", JSONArray(keys.toList()))
        }
        data.put("lists", lists)
        saveLocal(data)
    }

    fun isIn(collection: String, key: String): Boolean {
        val array = local().optJSONArray(collection) ?: return false
        return (0 until array.length()).any { array.optString(it) == key }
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
