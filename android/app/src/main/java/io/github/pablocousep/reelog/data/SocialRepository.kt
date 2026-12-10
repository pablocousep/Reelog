package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

/** Supabase-backed social operations using the same RLS-protected schema as Reelog web. */
internal object SocialIdentifiers {
    private val userIdPattern = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[1-8][0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$")

    fun requireUserId(value: String) {
        require(userIdPattern.matches(value)) { "Identificador de usuario no válido." }
    }
}

/** Supabase-backed social operations using the same RLS-protected schema as Reelog web. */
class SocialRepository(private val supabase: SupabaseClient) {
    data class Dashboard(
        val profile: JSONObject?,
        val friendships: JSONArray,
        val friends: JSONArray,
        val recommendations: JSONArray,
        val people: JSONArray
    )

    data class ActivityThread(
        val likes: JSONArray,
        val comments: JSONArray,
        val likedByMe: Boolean
    )

    private suspend fun ensureSession() {
        supabase.refreshIfNeeded() ?: error("Inicia sesión para continuar.")
    }

    private fun userId(): String = supabase.session()?.userId ?: error("Inicia sesión para continuar.")

    suspend fun load(): Dashboard {
        ensureSession()
        val uid = userId()
        val profileRows = supabase.request("/rest/v1/profiles?user_id=eq.$uid&select=*").optJSONArray("rows") ?: JSONArray()
        val friendships = supabase.request("/rest/v1/friendships?select=*").optJSONArray("rows") ?: JSONArray()
        val friends = supabase.request("/rest/v1/rpc/friend_libraries", "POST", JSONObject()).optJSONArray("rows") ?: JSONArray()
        val recommendations = supabase.request(
            "/rest/v1/recommendations?recipient=eq.$uid&select=*&order=created_at.desc&limit=40"
        ).optJSONArray("rows") ?: JSONArray()
        val otherIds = (0 until friendships.length()).mapNotNull { friendships.optJSONObject(it) }
            .flatMap { listOf(it.optString("requester"), it.optString("addressee")) }
            .filter { it.isNotBlank() && it != uid }.distinct()
        val people = if (otherIds.isEmpty()) JSONArray() else supabase.request(
            "/rest/v1/profiles?user_id=in.(" + otherIds.joinToString(",") + ")&select=user_id,username,name,photo"
        ).optJSONArray("rows") ?: JSONArray()
        return Dashboard(profileRows.optJSONObject(0), friendships, friends, recommendations, people)
    }

    suspend fun searchProfiles(query: String): JSONArray {
        ensureSession()
        val q = query.trim().lowercase().removePrefix("@")
        if (q.length < 2) return JSONArray()
        return supabase.request("/rest/v1/rpc/find_profiles", "POST", JSONObject().put("q", q))
            .optJSONArray("rows") ?: JSONArray()
    }

    suspend fun saveProfile(username: String, name: String, photo: String? = null) {
        ensureSession()
        val clean = username.trim().lowercase().removePrefix("@")
        require(clean.matches(Regex("[a-z0-9_.]{3,20}"))) { "Usuario inválido." }
        val body = JSONObject().put("user_id", userId()).put("username", clean).put("name", name.trim().take(60))
        if (photo != null) body.put("photo", photo)
        supabase.request("/rest/v1/profiles?on_conflict=user_id", "POST", body, prefer = "return=minimal,resolution=merge-duplicates")
    }

    suspend fun requestFriend(target: String) {
        SocialIdentifiers.requireUserId(target)
        ensureSession()
        require(target != userId())
        supabase.request("/rest/v1/friendships", "POST",
            JSONObject().put("requester", userId()).put("addressee", target), prefer = "return=minimal")
    }

    suspend fun acceptFriend(requester: String) {
        SocialIdentifiers.requireUserId(requester)
        ensureSession()
        supabase.request("/rest/v1/friendships?requester=eq.$requester&addressee=eq.${userId()}",
            "PATCH", JSONObject().put("status", "accepted"), prefer = "return=minimal")
    }

    suspend fun removeFriend(target: String) {
        SocialIdentifiers.requireUserId(target)
        ensureSession()
        val me = userId()
        val filter = "or=(and(requester.eq.$me,addressee.eq.$target),and(requester.eq.$target,addressee.eq.$me))"
        supabase.request("/rest/v1/friendships?$filter", "DELETE", prefer = "return=minimal")
    }

    suspend fun block(target: String) {
        SocialIdentifiers.requireUserId(target)
        ensureSession()
        require(target != userId()) { "No puedes bloquear tu propia cuenta." }
        supabase.request("/rest/v1/rpc/block_user", "POST", JSONObject().put("target", target))
    }

    suspend fun unblock(target: String) {
        SocialIdentifiers.requireUserId(target)
        ensureSession()
        supabase.request("/rest/v1/rpc/unblock_user", "POST", JSONObject().put("target", target))
    }

    suspend fun sendRecommendation(targets: Collection<String>, key: String, item: JSONObject, note: String = "") {
        ensureSession()
        require(targets.isNotEmpty()) { "Selecciona al menos un amigo." }
        targets.distinct().forEach { target ->
            SocialIdentifiers.requireUserId(target)
            require(target != userId()) { "No puedes recomendar títulos a tu propia cuenta." }
            supabase.request("/rest/v1/recommendations", "POST",
                JSONObject().put("recipient", target).put("k", key)
                    .put("item", item).put("note", note.trim().take(280)), prefer = "return=minimal")
        }
    }
    suspend fun markRecommendationsSeen() {
        ensureSession()
        val uid = userId()
        supabase.request("/rest/v1/recommendations?recipient=eq.$uid&seen=eq.false",
            "PATCH", JSONObject().put("seen", true), prefer = "return=minimal")
    }

    /** Fetches the discussion and reactions for one activity item; RLS limits it to friend threads. */
    suspend fun loadActivityThread(owner: String, key: String): ActivityThread {
        SocialIdentifiers.requireUserId(owner)
        require(key.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        ensureSession()
        val likes = supabase.request(
            "/rest/v1/activity_likes?activity_owner=eq.$owner&item_key=eq.$key&select=id,user_id,created_at&order=created_at.asc"
        ).optJSONArray("rows") ?: JSONArray()
        val comments = supabase.request(
            "/rest/v1/activity_comments?activity_owner=eq.$owner&item_key=eq.$key&select=id,user_id,parent_id,body,created_at&order=created_at.asc&limit=100"
        ).optJSONArray("rows") ?: JSONArray()
        val uid = userId()
        val liked = (0 until likes.length()).any { likes.optJSONObject(it)?.optString("user_id") == uid }
        return ActivityThread(likes, comments, liked)
    }

    /** Toggles the current user's unique reaction for an activity item. */
    suspend fun toggleActivityLike(owner: String, key: String): Boolean {
        SocialIdentifiers.requireUserId(owner)
        require(key.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        ensureSession()
        val uid = userId()
        val filter = "activity_owner=eq.$owner&item_key=eq.$key&user_id=eq.$uid"
        val existing = supabase.request("/rest/v1/activity_likes?$filter&select=id&limit=1")
            .optJSONArray("rows")?.optJSONObject(0)
        if (existing != null) {
            supabase.request("/rest/v1/activity_likes?$filter", "DELETE", prefer = "return=minimal")
            return false
        }
        supabase.request("/rest/v1/activity_likes", "POST",
            JSONObject().put("activity_owner", owner).put("item_key", key),
            prefer = "return=minimal")
        return true
    }

    /** Posts a top-level comment or a reply in the same RLS-protected discussion thread. */
    suspend fun commentActivity(owner: String, key: String, body: String, parentId: String? = null) {
        SocialIdentifiers.requireUserId(owner)
        require(key.matches(Regex("[mt]\\d+"))) { "Título no válido." }
        ensureSession()
        val clean = body.trim()
        require(clean.isNotEmpty() && clean.length <= 1000) { "El comentario debe tener entre 1 y 1.000 caracteres." }
        if (parentId != null) require(parentId.matches(Regex("[0-9a-fA-F-]{36}"))) { "Respuesta no válida." }
        val payload = JSONObject().put("activity_owner", owner).put("item_key", key).put("body", clean)
        if (parentId != null) payload.put("parent_id", parentId)
        supabase.request("/rest/v1/activity_comments", "POST", payload, prefer = "return=minimal")
    }

    suspend fun reportUser(target: String, reason: String) {
        SocialIdentifiers.requireUserId(target)
        ensureSession()
        require(target != userId()) { "Usuario no válido." }
        val clean = reason.trim().take(500)
        require(clean.isNotBlank()) { "Indica el motivo de la denuncia." }
        supabase.request("/rest/v1/reports", "POST",
            JSONObject().put("reported", target).put("reason", clean), prefer = "return=minimal")
    }

}
