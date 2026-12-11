package io.github.pablocousep.reelog.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay

/**
 * Modelo compatible con las claves que ya usa Reelog web.
 * No modifica ni elimina datos existentes del usuario en la nube.
 */
class LibraryStore(context: Context, private val supabase: SupabaseClient) {
    private val prefs = context.getSharedPreferences("reelog_native_library", Context.MODE_PRIVATE)
    private var revision: Long? = null
    private val syncMutex = Mutex()
    private val localLock = this
    private val syncGeneration = mutableMapOf<String, Long>()
    private fun scoped(userId: String, key: String): String = "$userId:$key"

    private fun scoped(key: String): String =
        scoped(supabase.session()?.userId ?: "signed_out", key)

    private fun localFor(userId: String): JSONObject = synchronized(localLock) {
        runCatching {
            JSONObject(prefs.getString(scoped(userId, "library"), "{}") ?: "{}")
        }.getOrElse { JSONObject() }
    }

    /**
     * Preserve the pre-login library when a user signs in for the first time on this
     * device. Account values win duplicate-key conflicts; guest-only entries are added.
     * The guest cache is retained until a cloud sync succeeds, making retries idempotent.
     */
    private fun adoptGuestLibrary(uid: String) = synchronized(localLock) {
        val guestLibrary = runCatching {
            JSONObject(prefs.getString("signed_out:library", "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        val accountKey = "$uid:library"
        val accountLibrary = runCatching {
            JSONObject(prefs.getString(accountKey, "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        val editor = prefs.edit()
        if (guestLibrary.length() > 0) {
            val merged = LibraryMergeEngine.mergeGuestIntoAccount(guestLibrary, accountLibrary)
            editor.putString(accountKey, merged.toString())
                .putBoolean("$uid:dirty", true)
        }
        val guestCheckIn = prefs.getString("signed_out:active_checkin", null)
        if (guestCheckIn != null && !prefs.contains("$uid:active_checkin")) {
            editor.putString("$uid:active_checkin", guestCheckIn)
        }
        editor.apply()
    }

    private fun clearGuestLibraryCache() = synchronized(localLock) {
        prefs.edit()
            .remove("signed_out:library")
            .remove("signed_out:dirty")
            .remove("signed_out:synced_library")
            .remove("signed_out:active_checkin")
            .apply()
    }

    data class Snapshot(
        val watchlist: JSONArray,
        val watched: JSONArray,
        val favorites: JSONArray,
        val lists: JSONArray,
        val ratings: JSONObject,
        val episodes: JSONObject,
        val items: JSONObject
    )

    fun local(): JSONObject = synchronized(localLock) {
        try {
            JSONObject(prefs.getString(scoped("library"), "{}") ?: "{}")
        } catch (_: Exception) { JSONObject() }
    }

    fun saveLocal(data: JSONObject) = synchronized(localLock) {
        prefs.edit().putString(scoped("library"), data.toString())
            .putBoolean(scoped("dirty"), true).apply()
    }

    /** Cache TMDB runtime/genre metadata for already tracked titles used by statistics. */
    @Synchronized
    fun rememberMetadata(mediaKey: String, details: JSONObject) {
        val data = local()
        val enriched = LibraryMetadataEnricher.enrich(data, mediaKey, details) ?: return
        if (enriched.toString() != data.toString()) saveLocal(enriched)
    }

    /** Device-local playback timer, scoped per authenticated user and not synced to cloud. */
    fun activeCheckIn(): JSONObject? = synchronized(localLock) {
        val raw = prefs.getString(scoped("active_checkin"), null) ?: return@synchronized null
        runCatching { JSONObject(raw) }.getOrNull()
    }

    fun saveActiveCheckIn(session: JSONObject?) = synchronized(localLock) {
        val editor = prefs.edit()
        if (session == null) editor.remove(scoped("active_checkin"))
        else editor.putString(scoped("active_checkin"), session.toString())
        editor.apply()
    }

    /** Removes this authenticated user's cached library only after the remote account deletion succeeds. */
    fun clearCurrentAccountLocalData() = synchronized(localLock) {
        val uid = supabase.session()?.userId ?: error("No hay una cuenta activa.")
        syncGeneration[uid] = (syncGeneration[uid] ?: 0L) + 1L
        val editor = prefs.edit()
        listOf("library", "dirty", "synced_library", "active_checkin").forEach { key ->
            editor.remove("$uid:$key")
        }
        editor.apply()
        revision = null
    }

    fun counts(data: JSONObject = local()): Map<String, Int> = mapOf(
        "Pendientes" to data.optJSONArray("watchlist").lengthOrZero(),
        "Vistas" to data.optJSONArray("watched").lengthOrZero(),
        "Favoritos" to data.optJSONArray("favorites").lengthOrZero(),
        "Listas" to data.optJSONArray("lists").lengthOrZero()
    )

    suspend fun sync(): JSONObject = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val accountId = supabase.session()?.userId ?: error("Inicia sesión para continuar.")
            val generationAtStart = synchronized(localLock) { syncGeneration[accountId] ?: 0L }
            adoptGuestLibrary(accountId)
            var lastConflict: Exception? = null
            for (attempt in 0 until LibrarySyncRetryPolicy.MAX_ATTEMPTS) {
                check(synchronized(localLock) { (syncGeneration[accountId] ?: 0L) == generationAtStart }) {
                    "La cuenta se ha eliminado durante la sincronización."
                }
                // Reload the cloud snapshot after every revision conflict. The original
                // local snapshot and synced base remain intact, so the next three-way
                // merge can incorporate edits made by the other device.
                val remote = supabase.loadLibrary(accountId)
                val cloudData = remote.optJSONObject("data") ?: JSONObject()
                revision = if (remote.isNull("rev")) null else remote.optLong("rev")
                val localBeforeSync = localFor(accountId)
                val base = try {
                    JSONObject(prefs.getString(scoped(accountId, "synced_library"), "{}") ?: "{}")
                } catch (_: Exception) { JSONObject() }
                val dirty = prefs.getBoolean(scoped(accountId, "dirty"), false)
                val merged = if (dirty && localBeforeSync.length() > 0) {
                    LibraryMergeEngine.merge(localBeforeSync, cloudData, base)
                } else {
                    JSONObject(cloudData.toString()).also { LibraryMergeEngine.normalizeCollections(it) }
                }
                val changed = merged.toString() != cloudData.toString()
                if (changed) {
                    try {
                        revision = supabase.saveLibrary(merged, revision, accountId)
                    } catch (e: Exception) {
                        if (!LibrarySyncRetryPolicy.shouldRetry(e, attempt)) throw e
                        lastConflict = e
                        delay(LibrarySyncRetryPolicy.backoffMillis(attempt))
                        continue
                    }
                }
                synchronized(localLock) {
                    check((syncGeneration[accountId] ?: 0L) == generationAtStart) {
                        "La cuenta se ha eliminado durante la sincronización."
                    }
                    val currentLocal = try {
                        JSONObject(prefs.getString(scoped(accountId, "library"), "{}") ?: "{}")
                    } catch (_: Exception) { JSONObject() }
                    val changedDuringSync = currentLocal.toString() != localBeforeSync.toString()
                    // Rebase edits made while the request was in flight on top of the
                    // snapshot that was just saved. Otherwise the next sync would mistake
                    // cloud-only keys in that snapshot for local deletions.
                    val localAfterSync = if (changedDuringSync) {
                        LibraryMergeEngine.merge(currentLocal, merged, localBeforeSync)
                    } else merged
                    prefs.edit().putString(scoped(accountId, "library"), localAfterSync.toString())
                        .putBoolean(scoped(accountId, "dirty"), changedDuringSync)
                        .putString(scoped(accountId, "synced_library"), merged.toString()).apply()
                }
                clearGuestLibraryCache()
                return@withLock merged
            }
            throw lastConflict ?: IllegalStateException("No se pudo sincronizar la biblioteca tras varios intentos.")
        }
    }

    @Synchronized

    fun setMembership(media: MediaTitle, collection: String, enabled: Boolean) {
        require(collection in setOf("watchlist", "watched", "favorites")) { "Colección no válida." }
        val data = local()
        val values = data.optJSONArray(collection).asStringSet()
        if (enabled) values.add(media.key) else values.remove(media.key)
        data.put(collection, JSONArray(values))
        val items = data.optJSONObject("items") ?: JSONObject()
        val previous = items.optJSONObject(media.key) ?: JSONObject()
        items.put(media.key, previous.put("key", media.key).put("tmdb", media.id).put("mt", media.type)
            .put("id", media.id).put("type", if (media.type == "tv") "serie" else "película")
            .put("title", media.title).put("overview", media.overview).put("poster", media.posterUrl ?: "")
            .put("backdrop", media.backdropUrl ?: "").put("date", media.releaseDate)
            .put("year", media.releaseDate.take(4)).put("rating", media.rating))
        data.put("items", items)
        if (collection == "watchlist" && enabled) {
            // Keep the two primary states mutually exclusive, matching the
            // existing "mark as watched" and date-editing behaviour.
            val watched = data.optJSONArray("watched").asStringSet()
            watched.remove(media.key)
            data.put("watched", JSONArray(watched))
            val dates = data.optJSONObject("watchedAt") ?: JSONObject()
            dates.remove(media.key)
            data.put("watchedAt", dates)
            val diary = data.optJSONArray("diary") ?: JSONArray()
            val kept = JSONArray()
            for (i in 0 until diary.length()) {
                val entry = diary.optJSONObject(i) ?: continue
                if (entry.optString("k") != media.key) kept.put(entry)
            }
            data.put("diary", kept)
        }
        if (collection == "watched") {
            val dates = data.optJSONObject("watchedAt") ?: JSONObject()
            var diary = data.optJSONArray("diary") ?: JSONArray()
            if (enabled) {
                val stamp = dates.optString(media.key).ifBlank { java.time.LocalDate.now().toString() }
                dates.put(media.key, stamp)
                val pending = data.optJSONArray("watchlist").asStringSet()
                pending.remove(media.key)
                data.put("watchlist", JSONArray(pending))
                if ((0 until diary.length()).none { diary.optJSONObject(it)?.optString("k") == media.key })
                    diary.put(JSONObject().put("id", "v-" + media.key).put("k", media.key).put("d", stamp)
                        .put("r", data.optJSONObject("ratings")?.optInt(media.key) ?: 0).put("note", ""))
            } else {
                dates.remove(media.key)
                val kept = JSONArray()
                for (i in 0 until diary.length()) {
                    val entry = diary.optJSONObject(i) ?: continue
                    if (entry.optString("k") != media.key) kept.put(entry)
                }
                diary = kept
            }
            data.put("watchedAt", dates)
            data.put("diary", diary)
        }
        val activity = data.optJSONArray("activity") ?: JSONArray()
        val verb = when (collection) {
            "watched" -> if (enabled) "watched" else "unwatched"
            "favorites" -> if (enabled) "fav" else "unfav"
            else -> if (enabled) "added" else "removed"
        }
        activity.put(0, JSONObject().put("k", media.key).put("verb", verb).put("x", "").put("t", System.currentTimeMillis()))
        while (activity.length() > 50) activity.remove(activity.length() - 1)
        data.put("activity", activity)
        LibraryMergeEngine.normalizeCollections(data)
        saveLocal(data)
    }

    @Synchronized

    fun setRating(media: MediaTitle, rating: Int) {
        require(rating in 0..5) { "La valoración debe estar entre 0 y 5." }
        val data = local()
        val ratings = data.optJSONObject("ratings") ?: JSONObject()
        if (rating == 0) ratings.remove(media.key) else ratings.put(media.key, rating)
        data.put("ratings", ratings)
        saveLocal(data)
    }
    @Synchronized
    fun setWatchedDate(mediaKey: String, date: String) {
        require(mediaKey.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        val clean = date.trim()
        val parsed = try { java.time.LocalDate.parse(clean) } catch (_: Exception) { error("Usa una fecha válida con formato AAAA-MM-DD.") }
        val normalized = parsed.toString()
        val data = local()
        val watched = data.optJSONArray("watched").asStringSet()
        watched.add(mediaKey)
        data.put("watched", JSONArray(watched))
        val watchlist = data.optJSONArray("watchlist").asStringSet()
        watchlist.remove(mediaKey)
        data.put("watchlist", JSONArray(watchlist))
        val dates = data.optJSONObject("watchedAt") ?: JSONObject()
        dates.put(mediaKey, normalized)
        data.put("watchedAt", dates)
        val diary = data.optJSONArray("diary") ?: JSONArray()
        val latestEntry = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .filter { it.optString("k") == mediaKey }
            .maxByOrNull { it.optString("d") }
        if (latestEntry != null) latestEntry.put("d", normalized)
        else diary.put(JSONObject().put("id", "v-" + mediaKey).put("k", mediaKey)
            .put("d", normalized).put("r", data.optJSONObject("ratings")?.optInt(mediaKey) ?: 0).put("note", ""))
        data.put("diary", diary)
        saveLocal(data)
    }

    /** Adds a separate viewing event instead of overwriting earlier diary history. */
    @Synchronized
    fun addDiaryEntry(mediaKey: String, date: String, note: String, rating: Int = 0) {
        require(mediaKey.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        val cleanDate = try { java.time.LocalDate.parse(date.trim()).toString() }
            catch (_: Exception) { error("Usa una fecha válida con formato AAAA-MM-DD.") }
        require(rating in 0..5) { "La valoración debe estar entre 0 y 5." }
        val data = local()
        val watched = data.optJSONArray("watched").asStringSet()
        watched.add(mediaKey)
        data.put("watched", JSONArray(watched))
        val watchlist = data.optJSONArray("watchlist").asStringSet()
        watchlist.remove(mediaKey)
        data.put("watchlist", JSONArray(watchlist))
        val dates = data.optJSONObject("watchedAt") ?: JSONObject()
        dates.put(mediaKey, cleanDate)
        data.put("watchedAt", dates)
        val diary = data.optJSONArray("diary") ?: JSONArray()
        val id = "v-" + mediaKey + "-" + java.util.UUID.randomUUID().toString().take(8)
        diary.put(JSONObject().put("id", id).put("k", mediaKey).put("d", cleanDate)
            .put("r", rating).put("note", note.trim().take(2000)))
        data.put("diary", diary)
        saveLocal(data)
    }

    @Synchronized
    fun updateDiaryEntry(entryId: String, date: String, note: String, rating: Int) {
        require(entryId.isNotBlank() && entryId.length <= 120) { "Registro del diario no válido." }
        val cleanDate = try { java.time.LocalDate.parse(date.trim()).toString() }
            catch (_: Exception) { error("Usa una fecha válida con formato AAAA-MM-DD.") }
        require(rating in 0..5) { "La valoración debe estar entre 0 y 5." }
        val data = local()
        val diary = data.optJSONArray("diary") ?: JSONArray()
        val entry = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .firstOrNull { it.optString("id") == entryId }
            ?: error("No se encontró el visionado.")
        val mediaKey = entry.optString("k")
        require(mediaKey.matches(Regex("[mt]\\d+"))) { "Título del diario no válido." }
        entry.put("d", cleanDate).put("note", note.trim().take(1000)).put("r", rating)
        val latest = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .filter { it.optString("k") == mediaKey }
            .maxByOrNull { it.optString("d") }
        if (latest?.optString("id") == entryId) {
            val dates = data.optJSONObject("watchedAt") ?: JSONObject()
            dates.put(mediaKey, cleanDate)
            data.put("watchedAt", dates)
            if (rating > 0) {
                val ratings = data.optJSONObject("ratings") ?: JSONObject()
                ratings.put(mediaKey, rating)
                data.put("ratings", ratings)
            }
        }
        data.put("diary", diary)
        saveLocal(data)
    }

    /** Mirrors the web diary: removing the final movie entry also clears its watched state. */
    @Synchronized
    fun deleteDiaryEntry(entryId: String) {
        require(entryId.isNotBlank() && entryId.length <= 120) { "Registro del diario no válido." }
        val data = local()
        val diary = data.optJSONArray("diary") ?: JSONArray()
        val target = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .firstOrNull { it.optString("id") == entryId }
            ?: error("No se encontró el visionado.")
        val mediaKey = target.optString("k")
        require(mediaKey.matches(Regex("[mt]\\d+"))) { "Título del diario no válido." }
        val kept = JSONArray()
        for (i in 0 until diary.length()) {
            val entry = diary.optJSONObject(i) ?: continue
            if (entry.optString("id") != entryId) kept.put(entry)
        }
        data.put("diary", kept)
        val remaining = (0 until kept.length()).mapNotNull { kept.optJSONObject(it) }
            .filter { it.optString("k") == mediaKey }
            .maxByOrNull { it.optString("d") }
        if (remaining == null && mediaKey.startsWith("m")) {
            val watched = data.optJSONArray("watched").asStringSet()
            watched.remove(mediaKey)
            data.put("watched", JSONArray(watched))
            val dates = data.optJSONObject("watchedAt") ?: JSONObject()
            dates.remove(mediaKey)
            data.put("watchedAt", dates)
        } else if (remaining != null && remaining.optString("d").isNotBlank()) {
            val dates = data.optJSONObject("watchedAt") ?: JSONObject()
            dates.put(mediaKey, remaining.optString("d"))
            data.put("watchedAt", dates)
        }
        saveLocal(data)
    }

    @Synchronized

    fun setDiaryNote(mediaKey: String, note: String) {
        require(mediaKey.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        val data = local()
        val diary = data.optJSONArray("diary") ?: JSONArray()
        val clean = note.trim().take(2000)
        val latestEntry = (0 until diary.length()).mapNotNull { diary.optJSONObject(it) }
            .filter { it.optString("k") == mediaKey }
            .maxByOrNull { it.optString("d") }
        if (latestEntry != null) latestEntry.put("note", clean)
        else if (clean.isNotBlank()) {
            val date = data.optJSONObject("watchedAt")?.optString(mediaKey).orEmpty().ifBlank { java.time.LocalDate.now().toString() }
            diary.put(JSONObject().put("id", "v-" + mediaKey).put("k", mediaKey).put("d", date)
                .put("r", data.optJSONObject("ratings")?.optInt(mediaKey) ?: 0).put("note", clean))
        }
        data.put("diary", diary)
        saveLocal(data)
    }
    @Synchronized
    fun setEpisodeVote(mediaKey: String, season: Int, episode: Int, rating: Int, mvp: String) {
        require(mediaKey.matches(Regex("[mt]\\d+")) && season > 0 && episode > 0) { "Episodio no válido." }
        require(rating in 0..5) { "La reacción debe estar entre 0 y 5." }
        val cleanMvp = mvp.trim().take(100)
        val data = local()
        val all = data.optJSONObject("epv") ?: JSONObject()
        val mediaVotes = all.optJSONObject(mediaKey) ?: JSONObject()
        val key = "${season}x$episode"
        if (rating == 0 && cleanMvp.isBlank()) mediaVotes.remove(key)
        else mediaVotes.put(key, JSONObject().put("r", rating).put("mvp", cleanMvp))
        if (mediaVotes.length() == 0) all.remove(mediaKey) else all.put(mediaKey, mediaVotes)
        data.put("epv", all)
        saveLocal(data)
    }

    @Synchronized
    fun setEpisodeWatched(
        mediaKey: String,
        season: Int,
        episode: Int,
        watched: Boolean,
        watchedDate: String? = null,
        totalEpisodes: Int? = null
    ) {
        require(mediaKey.matches(Regex("[mt]\\d+")) && season > 0 && episode > 0)
        require(totalEpisodes == null || totalEpisodes in 1..10_000) {
            "El total de episodios no es válido."
        }
        val normalizedDate = if (watched) {
            val parsed = try {
                java.time.LocalDate.parse(
                    watchedDate?.trim().takeUnless { it.isNullOrBlank() }
                        ?: java.time.LocalDate.now().toString()
                )
            } catch (_: Exception) {
                error("Usa una fecha válida con formato AAAA-MM-DD.")
            }
            require(!parsed.isAfter(java.time.LocalDate.now())) {
                "No puedes registrar episodios en una fecha futura."
            }
            parsed.toString()
        } else null
        val data = local()
        val all = data.optJSONObject("eps") ?: JSONObject()
        val progress = all.optJSONObject(mediaKey) ?: JSONObject()
        val episodeKey = "${season}x${episode}"
        if (watched) progress.put(episodeKey, normalizedDate)
        else progress.remove(episodeKey)
        if (progress.length() == 0) all.remove(mediaKey) else all.put(mediaKey, progress)
        data.put("eps", all)
        val activity = data.optJSONArray("activity") ?: JSONArray()
        activity.put(0, JSONObject().put("k", mediaKey).put("verb", "ep")
            .put("x", "T$season · E$episode").put("t", System.currentTimeMillis()))

        // Match the web client: completing every announced episode also completes the series.
        if (watched && totalEpisodes != null && progress.length() >= totalEpisodes) {
            val watchedKeys = data.optJSONArray("watched").asStringSet()
            val newlyCompleted = watchedKeys.add(mediaKey)
            data.put("watched", JSONArray(watchedKeys))
            val pendingKeys = data.optJSONArray("watchlist").asStringSet()
            pendingKeys.remove(mediaKey)
            data.put("watchlist", JSONArray(pendingKeys))
            val dates = data.optJSONObject("watchedAt") ?: JSONObject()
            val lastEpisodeDate = progress.keys().asSequence()
                .mapNotNull { progress.optString(it).takeIf(String::isNotBlank) }
                .maxOrNull() ?: normalizedDate.orEmpty()
            dates.put(mediaKey, lastEpisodeDate)
            data.put("watchedAt", dates)
            if (newlyCompleted) {
                activity.put(0, JSONObject().put("k", mediaKey).put("verb", "watched")
                    .put("x", "").put("t", System.currentTimeMillis()))
            }
        }
        while (activity.length() > 50) activity.remove(activity.length() - 1)
        data.put("activity", activity)
        saveLocal(data)
    }
    @Synchronized
    fun createList(name: String, tierList: Boolean = false) {
        val clean = name.trim().take(60)
        require(clean.isNotEmpty()) { "Escribe un nombre para la lista." }
        val data = local()
        val lists = data.optJSONArray("lists") ?: JSONArray()
        val id = "l" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)
        val list = JSONObject().put("id", id).put("name", clean).put("items", JSONArray())
        if (tierList) list.put("kind", "tier").put("tiers", JSONObject())
        lists.put(list)
        data.put("lists", lists)
        saveLocal(data)
    }

    /** Assigns a web-compatible S/A/B/C/D tier to a title in a custom tier list. */
    @Synchronized
    fun setTier(listId: String, mediaKey: String, tier: String) {
        require(mediaKey.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        require(tier in setOf("", "S", "A", "B", "C", "D")) { "Nivel de tier list no válido." }
        val data = local()
        val lists = data.optJSONArray("lists") ?: JSONArray()
        var found = false
        for (i in 0 until lists.length()) {
            val list = lists.optJSONObject(i) ?: continue
            if (list.optString("id") != listId) continue
            require(list.optString("kind") == "tier") { "Esta lista no es una tier list." }
            val items = list.optJSONArray("items") ?: JSONArray()
            require((0 until items.length()).any { items.optString(it) == mediaKey }) {
                "El título no pertenece a esta tier list."
            }
            val tiers = list.optJSONObject("tiers") ?: JSONObject()
            if (tier.isBlank()) tiers.remove(mediaKey) else tiers.put(mediaKey, tier)
            list.put("tiers", tiers)
            found = true
            break
        }
        require(found) { "No se encontró la tier list." }
        data.put("lists", lists)
        saveLocal(data)
    }

    /** Reorders a list without losing unrecognised legacy metadata. */
    @Synchronized
    fun moveListItem(listId: String, mediaKey: String, delta: Int) {
        require(delta == -1 || delta == 1) { "Movimiento no válido." }
        val data = local()
        val lists = data.optJSONArray("lists") ?: JSONArray()
        var found = false
        for (i in 0 until lists.length()) {
            val list = lists.optJSONObject(i) ?: continue
            if (list.optString("id") != listId) continue
            val items = list.optJSONArray("items") ?: JSONArray()
            val ordered = (0 until items.length()).map { items.optString(it) }.toMutableList()
            val current = ordered.indexOf(mediaKey)
            require(current >= 0) { "El título no pertenece a esta lista." }
            val target = current + delta
            if (target in ordered.indices) {
                val value = ordered[current]
                ordered[current] = ordered[target]
                ordered[target] = value
                list.put("items", JSONArray(ordered))
                list.put("manual", true)
            }
            found = true
            break
        }
        require(found) { "No se encontró la lista." }
        data.put("lists", lists)
        saveLocal(data)
    }

    /** Persists visible/reordered home modules using the same top-level field as Reelog web. */
    @Synchronized
    fun setHomeBlocks(blocks: List<Pair<String, Boolean>>) {
        val defaults = listOf("hero", "cont", "wl", "rec", "trend", "movies", "series")
        val enabled = blocks.filter { it.first in defaults }.distinctBy { it.first }.toMap()
        val ordered = blocks.map { it.first }.filter { it in defaults }.distinct().toMutableList()
        defaults.forEach { if (it !in ordered) ordered.add(it) }
        val saved = JSONArray()
        ordered.forEach { id ->
            saved.put(JSONObject().put("id", id).put("on", enabled[id] ?: true))
        }
        val data = local()
        data.put("home", saved)
        saveLocal(data)
    }

    /** Persists preferred Spanish streaming providers in the web-compatible prefs.myProv field. */
    @Synchronized
    fun setPreferredProviders(providerIds: List<Int>) {
        val data = local()
        val prefs = data.optJSONObject("prefs") ?: JSONObject()
        prefs.put("myProv", ProviderPreferences.jsonArray(providerIds))
        data.put("prefs", prefs)
        saveLocal(data)
    }

    /** Persists user preferences in the same JSON field used by the web app. */
    @Synchronized
    fun setPreference(key: String, value: Boolean) {
        require(key in setOf("spoil", "epPoll")) { "Preferencia no válida." }
        val data = local()
        val prefs = data.optJSONObject("prefs") ?: JSONObject()
        prefs.put(key, value)
        data.put("prefs", prefs)
        saveLocal(data)
    }

    @Synchronized

    fun addToList(listId: String, media: MediaTitle) {
        val data = local()
        val lists = data.optJSONArray("lists") ?: JSONArray()
        var found = false
        for (i in 0 until lists.length()) {
            val list = lists.optJSONObject(i) ?: continue
            if (list.optString("id") != listId) continue
            val items = list.optJSONArray("items") ?: JSONArray()
            val keys = (0 until items.length()).map { items.optString(it) }.toMutableSet()
            keys.add(media.key)
            list.put("items", JSONArray(keys.toList()))
            found = true
            break
        }
        require(found) { "No se encontró la lista." }
        val allItems = data.optJSONObject("items") ?: JSONObject()
        allItems.put(media.key, JSONObject().put("key", media.key).put("tmdb", media.id).put("mt", media.type)
            .put("id", media.id).put("type", if (media.type == "tv") "serie" else "película")
            .put("title", media.title).put("overview", media.overview).put("poster", media.posterUrl ?: "")
            .put("backdrop", media.backdropUrl ?: "").put("date", media.releaseDate)
            .put("year", media.releaseDate.take(4)).put("rating", media.rating))
        data.put("items", allItems).put("lists", lists)
        saveLocal(data)
    }

    @Synchronized

    fun applyImported(media: MediaTitle, record: ExternalImportRecord) {
        if (record.watchlist && !record.watched) setMembership(media, "watchlist", true)
        if (record.favorite) setMembership(media, "favorites", true)
        if (record.watched && record.season == null && record.episode == null) {
            val date = record.date ?: java.time.LocalDate.now().toString()
            saveLocal(DiaryImportMerger.addImportedEvent(local(), media.key, date, record.rating ?: 0))
            // The imported event exists before membership is applied, so setMembership
            // does not synthesize and duplicate the legacy single diary entry.
            setMembership(media, "watched", true)
        }
        record.rating?.let { setRating(media, it) }
        if (record.season != null && record.episode != null) {
            setEpisodeWatched(media.key, record.season, record.episode, true)
            record.date?.let { date ->
                val data = local()
                val all = data.optJSONObject("eps") ?: JSONObject()
                val progress = all.optJSONObject(media.key) ?: JSONObject()
                progress.put("${record.season}x${record.episode}", date)
                all.put(media.key, progress)
                data.put("eps", all)
                saveLocal(data)
            }
        }
    }

    @Synchronized

    fun deleteList(listId: String) {
        val data = local()
        val lists = data.optJSONArray("lists") ?: JSONArray()
        val kept = JSONArray()
        for (i in 0 until lists.length()) {
            val list = lists.optJSONObject(i) ?: continue
            if (list.optString("id") != listId) kept.put(list)
        }
        data.put("lists", kept)
        saveLocal(data)
    }

    fun exportBackup(): String {
        val fields = listOf("watchlist", "watched", "watchedAt", "favorites", "lists", "ratings",
            "activity", "items", "eps", "epv", "prefs", "home", "diary")
        val data = local()
        val payload = JSONObject()
        fields.forEach { key ->
            if (data.has(key)) payload.put(key, data.get(key))
            else if (key in setOf("watchlist", "watched", "favorites", "lists", "diary", "activity")) payload.put(key, JSONArray())
            else if (key in setOf("watchedAt", "ratings", "items", "eps", "epv", "prefs")) payload.put(key, JSONObject())
        }
        return JSONObject().put("app", "reelog").put("version", 5)
            .put("exported", java.time.Instant.now().toString()).put("data", payload).toString(2)
    }

    /** Imports a Reelog JSON backup without deleting existing cloud-library entries. */
    @Synchronized
    fun importBackup(raw: String) {
        val root = JSONObject(raw)
        require(root.optString("app") in setOf("reelog", "cinevault")) { "El archivo no es una copia de Reelog." }
        val incoming = root.optJSONObject("data") ?: error("La copia no contiene datos.")
        listOf("watchlist", "watched", "favorites").forEach { key ->
            val array = incoming.optJSONArray(key) ?: JSONArray()
            for (i in 0 until array.length()) require(array.opt(i) is String) { "Formato de biblioteca no válido." }
        }
        // Older exports may omit empty maps; missing collections are treated as empty.
        val current = local()
        listOf("watchlist", "watched", "favorites").forEach { key ->
            val merged = current.optJSONArray(key).asStringSet()
            merged.addAll(incoming.optJSONArray(key).asStringSet())
            current.put(key, JSONArray(merged))
        }
        listOf("ratings", "items", "watchedAt", "eps", "epv", "prefs").forEach { key ->
            val merged = JSONObject(current.optJSONObject(key)?.toString() ?: "{}")
            val add = incoming.optJSONObject(key) ?: JSONObject()
            add.keys().forEach { k -> merged.put(k, add.get(k)) }
            if (merged.length() > 0) current.put(key, merged)
        }
        listOf("lists", "diary", "activity").forEach { key ->
            val merged = LinkedHashMap<String, JSONObject>()
            val old = current.optJSONArray(key) ?: JSONArray()
            val add = incoming.optJSONArray(key) ?: JSONArray()
            listOf(old, add).forEach { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val id = item.optString("id").ifBlank { item.optString("k") + ":" + item.optLong("t") }
                    if (id.isNotBlank()) merged[id] = item
                }
            }
            if (merged.isNotEmpty()) current.put(key, JSONArray(merged.values.toList()))
        }
        incoming.optJSONArray("home")?.let { current.put("home", it) }
        LibraryMergeEngine.normalizeCollections(current)
        saveLocal(current)
    }
    fun isIn(collection: String, key: String): Boolean {
        val array = local().optJSONArray(collection) ?: return false
        return (0 until array.length()).any { array.optString(it) == key }
    }

    private fun JSONArray?.lengthOrZero() = this?.length() ?: 0

    private fun JSONArray?.asStringSet(): LinkedHashSet<String> {
        val result = LinkedHashSet<String>()
        if (this != null) for (i in 0 until length()) {
            val value = optString(i)
            if (value.isNotBlank() && value != "null") result.add(value)
        }
        return result
    }
}
