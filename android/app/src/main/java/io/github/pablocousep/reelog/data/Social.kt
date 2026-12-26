package io.github.pablocousep.reelog.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

/* =========================================================================
   AMIGOS (parte social de la web, SOC): amistad por solicitud en Supabase.
   Solo los amigos aceptados ven un extracto de tu biblioteca (supabase/social.sql).
   ========================================================================= */
object Social {
    var me: JSONObject? = null
    var rows: List<JSONObject> = emptyList()
    val people = HashMap<String, JSONObject>()
    var friends: List<JSONObject> = emptyList()
    var recos: MutableList<JSONObject> = mutableListOf()
    var t = 0L
    var err = ""
    private var busy: CompletableDeferred<Unit>? = null

    /** Al entrar o crear la cuenta (o si aún no lo tiene): se pide el nombre de usuario en ese momento */
    var askName by mutableStateOf(false)
    suspend fun checkName() { if (!on()) return; load(true); if (t > 0 && err.isEmpty() && me == null) askName = true }
    /** Sugerencia a partir del nombre de la cuenta (nunca del correo) */
    fun suggest(name: String?): String = java.text.Normalizer.normalize(name.orEmpty(), java.text.Normalizer.Form.NFD).lowercase()
        .replace(Regex("[^a-z0-9_.]"), "").take(20).takeIf { it.length >= 3 }.orEmpty()

    fun myId(): String? = Cloud.user?.id
    fun on() = Cloud.logged()
    fun pname(p: JSONObject?): String = p?.let { it.str("name").ifEmpty { "@" + it.str("username") } } ?: "Alguien"
    /** Solo miniaturas subidas desde la app o el avatar de Google: una URL ajena vería la IP de quien la carga */
    fun okPhoto(u: String?): Boolean = u != null && (Regex("^data:image/(jpeg|png|webp);base64,").containsMatchIn(u) || Regex("^https://[a-z0-9-]+\\.googleusercontent\\.com/").containsMatchIn(u))
    fun inviteUrl(): String = me?.let { Cloud.SITE + "?amigo=" + java.net.URLEncoder.encode(it.str("username"), "UTF-8") } ?: Cloud.SITE

    fun incoming() = rows.filter { it.str("status") == "pending" && it.str("addressee") == myId() }
    fun outgoing() = rows.filter { it.str("status") == "pending" && it.str("requester") == myId() }
    fun blocked() = rows.filter { it.str("status") == "blocked" && it.str("requester") == myId() }
    fun unread(): Int = if (on() && t > 0) incoming().size + recos.count { !it.optBoolean("seen") } else 0
    fun friendOf(id: String) = friends.find { it.str("user_id") == id }
    fun data(f: JSONObject): JSONObject = f.optJSONObject("data") ?: JSONObject()
    fun relWith(id: String): String {
        val me = myId()
        val r = rows.find { (it.str("requester") == id && it.str("addressee") == me) || (it.str("addressee") == id && it.str("requester") == me) } ?: return "none"
        return when (r.str("status")) { "accepted" -> "friend"; "blocked" -> "blocked"; else -> if (r.str("requester") == me) "sent" else "received" }
    }

    /** Fichas que vienen de la biblioteca de un amigo: solo claves de TMDB, IGDB, Open Library o AniList y sus imágenes */
    private fun adopt(k: String, m: JSONObject?) {
        if (m == null || !Regex("^[mtgbc]\\d+$").matches(k) || m.str("key") != k || Store.cache[k] != null) return
        val c = JSONObject(m.toString())
        listOf("poster", "backdrop").forEach { f -> c.str(f).let { u -> if (!listOf("https://image.tmdb.org/", "https://images.igdb.com/", "https://covers.openlibrary.org/", "https://s4.anilist.co/").any { u.startsWith(it) }) c.put(f, JSONObject.NULL) } }
        c.put("title", c.str("title").take(200))
        Store.cache[k] = Title(k).apply { absorb(c) }
    }

    suspend fun load(force: Boolean = false) {
        if (!on()) return
        busy?.let { it.await(); return }
        if (!force && t > 0 && System.currentTimeMillis() - t < 60000) return
        val d = CompletableDeferred<Unit>(); busy = d
        try {
            val uid = myId()!!
            coroutineScope {
                val a = async { Cloud.sb("/rest/v1/profiles?user_id=eq.$uid&select=*") as? JSONArray }
                val b = async { Cloud.sb("/rest/v1/friendships?select=*") as? JSONArray }
                val c = async { Cloud.sb("/rest/v1/rpc/friend_libraries", "POST", JSONObject()) as? JSONArray }
                val e = async { Cloud.sb("/rest/v1/recommendations?recipient=eq.$uid&select=*&order=created_at.desc&limit=40") as? JSONArray }
                me = a.await().objects().firstOrNull(); rows = b.await().objects(); friends = c.await().objects()
                recos = e.await().objects().toMutableList()
            }
            people.clear(); friends.forEach { people[it.str("user_id")] = it }
            val others = rows.map { if (it.str("requester") == uid) it.str("addressee") else it.str("requester") }.toSet().filter { it !in people }
            if (others.isNotEmpty()) (Cloud.sb("/rest/v1/profiles?user_id=in.(${others.joinToString(",")})&select=user_id,username,name,photo,bio") as? JSONArray).objects().forEach { people[it.str("user_id")] = it }
            friends.forEach { f -> data(f).optJSONObject("items")?.let { its -> its.keys().forEach { k -> adopt(k, its.optJSONObject(k)) } } }
            recos.forEach { r -> r.optJSONObject("item")?.let { m -> val k = m.str("key"); if (k.isNotEmpty() && Store.cache[k] == null) Store.cache[k] = Title(k).apply { absorb(m) } } }
            t = System.currentTimeMillis(); err = ""
        } catch (e: Exception) {
            val m = e.message.orEmpty()
            err = if ((e as? HttpError)?.status == 404 || Regex("friend_libraries|profiles|friendships|schema cache|does not exist", RegexOption.IGNORE_CASE).containsMatchIn(m))
                "La parte social aún no está activada en la base de datos." else Cloud.explain(e)
        } finally { busy = null; d.complete(Unit); Bus.bump() }
    }

    /** Hace la operación, avisa y recarga (socDo) */
    suspend fun act(okMsg: String?, fn: suspend () -> Unit): String? {
        val r = try { fn(); okMsg } catch (e: Exception) { if ((e as? HttpError)?.status == 409) "Ya existe una solicitud con esa persona" else Cloud.explain(e) }
        load(true); return r
    }
    private val MIN = mapOf("Prefer" to "return=minimal")
    private fun pairQ(id: String): String { val me = myId(); return "or=(and(requester.eq.$me,addressee.eq.$id),and(requester.eq.$id,addressee.eq.$me))" }
    suspend fun request(id: String) = act("Solicitud enviada") { Cloud.sb("/rest/v1/friendships", "POST", JSONObject().put("requester", myId()).put("addressee", id), MIN) }
    suspend fun accept(id: String) = act("Ahora sois amigos") { Cloud.sb("/rest/v1/friendships?requester=eq.$id&addressee=eq.${myId()}", "PATCH", JSONObject().put("status", "accepted"), MIN) }
    suspend fun drop(id: String, msg: String) = act(msg) { Cloud.sb("/rest/v1/friendships?${pairQ(id)}", "DELETE", null, MIN) }
    suspend fun block(id: String) = act("Bloqueado") { Cloud.sb("/rest/v1/rpc/block_user", "POST", JSONObject().put("target", id)) }
    suspend fun unblock(id: String) = act("Desbloqueado") { Cloud.sb("/rest/v1/rpc/unblock_user", "POST", JSONObject().put("target", id)) }

    suspend fun find(q: String): List<JSONObject> {
        val r = (Cloud.sb("/rest/v1/rpc/find_profiles", "POST", JSONObject().put("q", q)) as? JSONArray).objects()
        r.forEach { p -> if (people[p.str("user_id")] == null) people[p.str("user_id")] = p }
        return r
    }

    /** Miniatura de 112 px de la foto para el perfil público */
    fun photoThumb(): String? {
        val p = Store.photo ?: return null
        if (p.startsWith("http")) return if (okPhoto(p)) p.take(1000) else null
        return try {
            val b = android.util.Base64.decode(p.substringAfter(","), android.util.Base64.DEFAULT)
            val bm = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size) ?: return null
            val s = minOf(bm.width, bm.height)
            val sq = android.graphics.Bitmap.createBitmap(bm, (bm.width - s) / 2, (bm.height - s) / 2, s, s)
            val sm = android.graphics.Bitmap.createScaledBitmap(sq, 112, 112, true)
            val o = java.io.ByteArrayOutputStream(); sm.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, o)
            "data:image/jpeg;base64," + android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)
        } catch (e: Exception) { null }
    }
    /** null si ha ido bien; si no, el mensaje de error */
    suspend fun saveProfile(u: String, n: String, bio: String? = null): String? = try {
        Cloud.sb("/rest/v1/profiles?on_conflict=user_id", "POST",
            JSONObject().put("user_id", myId()).put("username", u).put("name", n).put("photo", photoThumb() ?: JSONObject.NULL).apply { if (bio != null) put("bio", bio) },
            mapOf("Prefer" to "return=minimal,resolution=merge-duplicates"))
        load(true); null
    } catch (e: Exception) {
        if ((e as? HttpError)?.status == 409 || Regex("duplicate|unique", RegexOption.IGNORE_CASE).containsMatchIn(e.message.orEmpty())) "Ese nombre de usuario ya está cogido. Prueba otro." else Cloud.explain(e)
    }
    /** Tus datos con la misma forma que los de un amigo (friend_libraries): tu perfil se ve como lo ven ellos */
    fun myData(): JSONObject {
        val eps = JSONObject(); Store.eps.forEach { (k, v) -> if (v.isNotEmpty()) eps.put(k, v.size) }
        val games = JSONObject(); Store.games.forEach { (k, v) -> games.put(k, v) }
        return JSONObject().put("watched", JSONArray(Store.watched)).put("watchedAt", JSONObject(Store.watchedAt as Map<*, *>))
            .put("watchlist", JSONArray(Store.watchlist)).put("favorites", JSONArray(Store.favorites)).put("ratings", JSONObject(Store.ratings as Map<*, *>))
            .put("activity", JSONArray(Store.activity.map { it.json() })).put("diary", JSONArray(Store.diary.map { it.json() }))
            .put("lists", JSONArray(Store.lists.map { it.json() })).put("items", JSONObject()).put("eps", eps).put("games", games)
    }
    /** Al cambiar la foto en Ajustes, se actualiza también la del perfil */
    suspend fun photoSync() {
        if (!on() || me == null) return
        try { Cloud.sb("/rest/v1/profiles?user_id=eq.${myId()}", "PATCH", JSONObject().put("photo", photoThumb() ?: JSONObject.NULL), MIN) } catch (e: Exception) { }
    }
    suspend fun markRecosSeen() {
        if (recos.none { !it.optBoolean("seen") }) return
        try { Cloud.sb("/rest/v1/recommendations?recipient=eq.${myId()}&seen=eq.false", "PATCH", JSONObject().put("seen", true), MIN) } catch (e: Exception) { return }
        kotlinx.coroutines.delay(2500); recos.forEach { it.put("seen", true) }; Bus.bump()
    }
    fun deleteReco(id: Long) {
        recos.removeAll { it.optLong("id") == id }; Bus.bump()
        io.github.pablocousep.reelog.ui.Cloud0.launch { try { Cloud.sb("/rest/v1/recommendations?id=eq.$id", "DELETE", null, MIN) } catch (e: Exception) { } }
    }
    suspend fun recommend(k: String, ids: Collection<String>, note: String): String? = try {
        val m = Store.item(k)!!
        Cloud.sb("/rest/v1/recommendations", "POST", jarr(ids.map { JSONObject().put("recipient", it).put("k", k).put("item", m.slim()).put("note", note) }), MIN); null
    } catch (e: Exception) { Cloud.explain(e) }
    suspend fun report(id: String, why: String): String? = try {
        Cloud.sb("/rest/v1/reports", "POST", JSONObject().put("reported", id).put("reason", why.trim().take(500)), MIN); null
    } catch (e: Exception) { Cloud.explain(e) }

    /** Al cerrar sesión */
    fun clear() { me = null; rows = emptyList(); people.clear(); friends = emptyList(); recos = mutableListOf(); t = 0; err = "" }
}
