package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject

/** Supabase-backed social operations using the same RLS-protected schema as Reelog web. */
class SocialRepository(private val supabase: SupabaseClient) {
    data class Dashboard(
        val profile: JSONObject?,
        val friendships: JSONArray,
        val friends: JSONArray,
        val recommendations: JSONArray,
        val people: JSONArray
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
        ensureSession()
        require(target.isNotBlank() && target != userId())
        supabase.request("/rest/v1/friendships", "POST",
            JSONObject().put("requester", userId()).put("addressee", target), prefer = "return=minimal")
    }

    suspend fun acceptFriend(requester: String) {
        ensureSession()
        supabase.request("/rest/v1/friendships?requester=eq.$requester&addressee=eq.${userId()}",
            "PATCH", JSONObject().put("status", "accepted"), prefer = "return=minimal")
    }

    suspend fun removeFriend(target: String) {
        ensureSession()
        val me = userId()
        val filter = "or=(and(requester.eq.$me,addressee.eq.$target),and(requester.eq.$target,addressee.eq.$me))"
        supabase.request("/rest/v1/friendships?$filter", "DELETE", prefer = "return=minimal")
    }

    suspend fun block(target: String) {
        ensureSession()
        supabase.request("/rest/v1/rpc/block_user", "POST", JSONObject().put("target", target))
    }

    suspend fun unblock(target: String) {
        ensureSession()
        supabase.request("/rest/v1/rpc/unblock_user", "POST", JSONObject().put("target", target))
    }

    suspend fun sendRecommendation(targets: Collection<String>, key: String, item: JSONObject, note: String = "") {
        ensureSession()
        require(targets.isNotEmpty()) { "Selecciona al menos un amigo." }
        targets.distinct().forEach { target ->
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

}
