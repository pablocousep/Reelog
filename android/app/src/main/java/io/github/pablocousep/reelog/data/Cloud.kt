package io.github.pablocousep.reelog.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

data class User(val id: String, val email: String, val name: String, val avatar: String)

/** Cuenta y sincronización con Supabase: mismas tablas, misma fusión a tres bandas que la web */
object Cloud {
    const val URL = "https://dyxuvlfmzaoeezchatlv.supabase.co"
    const val KEY = "sb_publishable_ik6VjA27fGUEToDn7c3nsw_hYrDJTl-"
    const val SITE = "https://reelog.netlify.app/"
    private const val FILE = "reelog_sync.json"

    private var sy = JSONObject()           // {ses, rev, base, dirty, last}
    var user by mutableStateOf<User?>(null); private set
    var err by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var lastSync by mutableStateOf(0L); private set
    /** Sesión recién abierta: se está mirando qué hay en la cuenta */
    var entering by mutableStateOf(false); private set
    /** Primera sincronización en este dispositivo con una cuenta que ya existía */
    var onKnown: (() -> Unit)? = null
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pending: Job? = null
    private var again = false
    private var quiet = false
    private val lock = Mutex()

    fun init() {
        sy = Kv.obj(FILE); readUser(); lastSync = sy.optLong("last")
        if (!Store.hasLocalFile()) { sy.remove("rev"); sy.remove("base") }   // sin biblioteca aquí no hay versión común de la que fiarse
    }
    private fun saveSY() { Kv.write(FILE, sy.toString()) }
    private fun readUser() {
        val u = sy.optJSONObject("ses")?.optJSONObject("user")
        user = if (u != null && sy.optJSONObject("ses")?.strOrNull("access_token") != null) User(u.str("id"), u.str("email"), u.str("name"), u.str("avatar")) else null
    }
    fun logged() = user != null
    val dirty get() = sy.optBoolean("dirty")

    /* ---------------- HTTP ---------------- */

    suspend fun raw(path: String, method: String = "GET", body: Any? = null, auth: Boolean = true, headers: Map<String, String> = emptyMap()): Any? = withContext(Dispatchers.IO) {
        val rb = Request.Builder().url(URL + path).header("apikey", KEY)
        headers.forEach { (k, v) -> rb.header(k, v) }
        val ses = sy.optJSONObject("ses")
        if (auth && ses != null && !headers.containsKey("Authorization")) rb.header("Authorization", "Bearer " + ses.str("access_token"))
        val payload = body?.toString()?.toRequestBody("application/json".toMediaType())
        rb.method(method, payload ?: if (method == "GET") null else "".toRequestBody("application/json".toMediaType()))
        Net.http.newCall(rb.build()).execute().use { r ->
            val t = r.body?.string().orEmpty()
            val d: Any? = try { if (t.isEmpty()) null else if (t.trimStart().startsWith("[")) JSONArray(t) else JSONObject(t) } catch (e: Exception) { t }
            if (!r.isSuccessful) {
                val o = d as? JSONObject
                val msg = o?.let { it.strOrNull("msg") ?: it.strOrNull("error_description") ?: it.strOrNull("message") ?: it.strOrNull("error") } ?: "HTTP ${r.code}"
                throw HttpError(r.code, msg, o?.strOrNull("error_code") ?: o?.strOrNull("code"))
            }
            d
        }
    }

    private fun setSession(d: JSONObject) {
        val u = d.getJSONObject("user"); val md = u.optJSONObject("user_metadata") ?: JSONObject()
        val old = sy.optJSONObject("ses")?.optJSONObject("user") ?: JSONObject()
        val exp = d.optLong("expires_at").takeIf { it > 0 } ?: (System.currentTimeMillis() / 1000 + d.optLong("expires_in", 3600))
        sy.put("ses", JSONObject().put("access_token", d.str("access_token")).put("refresh_token", d.str("refresh_token")).put("expires_at", exp)
            .put("user", JSONObject().put("id", u.str("id")).put("email", u.str("email"))
                .put("name", md.strOrNull("full_name") ?: md.strOrNull("name") ?: old.str("name"))
                .put("avatar", md.strOrNull("avatar_url") ?: md.strOrNull("picture") ?: old.str("avatar"))))
        saveSY(); readUser()
    }

    private suspend fun fresh() {
        val ses = sy.optJSONObject("ses") ?: throw HttpError(401, "Sin sesión")
        if (ses.optLong("expires_at") - 60 > System.currentTimeMillis() / 1000) return
        try {
            setSession(raw("/auth/v1/token?grant_type=refresh_token", "POST", JSONObject().put("refresh_token", ses.str("refresh_token")), auth = false) as JSONObject)
        } catch (e: HttpError) {
            if (e.status in 400..499) { sy.remove("ses"); saveSY(); readUser() }
            throw e
        }
    }
    suspend fun sb(path: String, method: String = "GET", body: Any? = null, headers: Map<String, String> = emptyMap()): Any? { fresh(); return raw(path, method, body, true, headers) }

    fun explain(e: Throwable?): String {
        val m = e?.message.orEmpty(); val c = (e as? HttpError)?.code.orEmpty(); val st = (e as? HttpError)?.status ?: 0
        return when {
            Regex("invalid login|invalid_credentials", RegexOption.IGNORE_CASE).containsMatchIn(m + c) -> "Correo o contraseña incorrectos."
            Regex("not confirmed|email_not_confirmed", RegexOption.IGNORE_CASE).containsMatchIn(m + c) -> "Confirma tu correo con el enlace que te hemos enviado y vuelve a entrar."
            Regex("already registered|user_already_exists", RegexOption.IGNORE_CASE).containsMatchIn(m + c) -> "Ya hay una cuenta con ese correo: pulsa «Entrar»."
            m.contains("password", true) && Regex("6|short|weak", RegexOption.IGNORE_CASE).containsMatchIn(m) -> "La contraseña debe tener al menos 6 caracteres."
            st == 404 || Regex("libraries|relation|schema cache", RegexOption.IGNORE_CASE).containsMatchIn(m) -> "La base de datos no está preparada (falta ejecutar supabase/schema.sql)."
            st == 401 -> "La sesión ha caducado. Vuelve a entrar."
            e is java.io.IOException -> "Sin conexión con la nube. Se sincronizará cuando vuelva la red."
            else -> "No se pudo sincronizar: $m"
        }
    }

    /* ---------------- Fusión a tres bandas: base (última versión común), local y nube ---------------- */

    fun merge3(b: Any?, l: Any?, r: Any?, key: String? = null): Any? {
        if (jeq(l, r)) return l
        if (jeq(b, l)) return r                 // solo cambió la nube
        if (jeq(b, r)) return l                 // solo cambió este dispositivo
        if (l == null || r == null) return l ?: r   // borrado en un lado y editado en el otro: gana el que edita
        if (l is JSONArray && r is JSONArray) {
            val ls = (0 until l.length()).map { l.opt(it) }; val rs = (0 until r.length()).map { r.opt(it) }
            if (ls.all { it is String } && rs.all { it is String }) {   // conjuntos: se respetan altas y bajas de ambos lados
                val B = (b as? JSONArray)?.let { a -> (0 until a.length()).map { a.opt(it) }.toSet() } ?: emptySet()
                val L = ls.toSet(); val R = rs.toSet(); val out = JSONArray(); val seen = mutableSetOf<Any?>()
                (ls + rs).forEach { x -> if (seen.add(x) && ((x in L && x in R) || (x in L && x !in B) || (x in R && x !in B))) out.put(x) }
                return out
            }
            if (key == "lists" || key == "diary") {   // por id
                fun by(a: Any?): LinkedHashMap<String, JSONObject> = LinkedHashMap<String, JSONObject>().also { m -> (a as? JSONArray).objects().forEach { o -> o.strOrNull("id")?.let { m[it] = o } } }
                val BM = by(b); val LM = by(l); val RM = by(r); val out = JSONArray()
                (LM.keys + RM.keys).distinct().forEach { id -> merge3(BM[id], LM[id], RM[id], "list")?.let { out.put(it) } }
                return out
            }
            if (key == "activity") {
                val m = LinkedHashMap<String, JSONObject>()
                ((ls + rs).filterIsInstance<JSONObject>()).forEach { a -> if (a.str("k").isNotEmpty()) m[a.str("k") + a.str("verb") + a.optLong("t")] = a }
                return jarr(m.values.sortedByDescending { it.optLong("t") }.take(50))
            }
            return l
        }
        if (l is JSONObject && r is JSONObject) {
            val bb = b as? JSONObject ?: JSONObject(); val o = JSONObject()
            (l.keys().asSequence() + r.keys().asSequence()).toSet().forEach { k ->
                merge3(bb.opt(k), l.opt(k), r.opt(k), k)?.let { o.put(k, it) }
            }
            return o
        }
        return l
    }

    /** Cuántas cosas hay guardadas en una biblioteca (0 = vacía) */
    fun docSize(d: JSONObject?): Int = if (d == null) 0 else listOf("watched", "watchlist", "favorites", "lists", "ratings", "eps", "games", "diary", "activity")
        .sumOf { f -> when (val v = d.opt(f)) { is JSONArray -> v.length(); is JSONObject -> v.length(); else -> 0 } }
    /** Una biblioteca llena que aparece vacía de golpe es un fallo, no un borrado: se recupera del otro lado */
    fun docLost(a: JSONObject?, b: JSONObject?): Boolean { val x = docSize(a); val y = docSize(b); return (x == 0 && y >= 5) || (y == 0 && x >= 5) }
    /** Punto de partida de la fusión cuando no hay versión común: el lado vacío no aporta nada (ni sus ajustes de fábrica) */
    private fun docBase(l: JSONObject, r: JSONObject): JSONObject = if (docSize(l) == 0) l else if (docSize(r) == 0) r else JSONObject()

    /** Guarda en la nube solo si la versión no ha cambiado (rev): si otro dispositivo se adelantó, se vuelve a fusionar */
    private suspend fun push(data: JSONObject, rev: Int?): Int? {
        val uid = user!!.id; val now = isoUtc()
        if (rev == null) {
            sb("/rest/v1/libraries", "POST", JSONObject().put("user_id", uid).put("data", data).put("rev", 1).put("updated_at", now), mapOf("Prefer" to "return=minimal"))
            return 1
        }
        val r = sb("/rest/v1/libraries?user_id=eq.$uid&rev=eq.$rev", "PATCH", JSONObject().put("data", data).put("rev", rev + 1).put("updated_at", now), mapOf("Prefer" to "return=representation"))
        return if (r is JSONArray && r.length() > 0) rev + 1 else null
    }

    suspend fun sync(): Boolean {
        if (!logged()) return false
        if (!lock.tryLock()) { again = true; return false }
        busy = true; var known = false
        try {
            for (attempt in 0 until 4) {
                val uid = user!!.id
                val rows = sb("/rest/v1/libraries?user_id=eq.$uid&select=data,rev") as? JSONArray
                val row = rows?.optJSONObject(0)
                val local = Store.snapshot()
                val base = sy.optJSONObject("base")
                val myRev = if (sy.has("rev") && !sy.isNull("rev")) sy.optInt("rev") else null
                val lost = row != null && docLost(local, row.optJSONObject("data"))
                if (row != null && myRev == null) known = true
                var doc: JSONObject; val rev: Int?
                if (row == null) {
                    doc = local
                    rev = try { push(doc, null) } catch (e: HttpError) { if (e.status == 409) null else throw e }
                } else if (row.optInt("rev") == myRev && base != null && !lost) {   // nadie más ha tocado la nube
                    if (jeq(local, base)) { sy.put("dirty", false); break }
                    doc = local; rev = push(doc, row.optInt("rev"))
                } else {
                    val remote = row.optJSONObject("data") ?: JSONObject()
                    doc = merge3(if (lost || base == null) docBase(local, remote) else base, local, remote) as JSONObject
                    quiet = true; Store.applyDoc(doc); quiet = false
                    scope.launch { kotlinx.coroutines.delay(800); Tmdb.animeScan() }   // lo que llega de otro dispositivo, a su sección
                    doc = Store.snapshot()
                    rev = if (jeq(doc, remote)) row.optInt("rev") else push(doc, row.optInt("rev"))
                }
                if (rev != null) { sy.put("rev", rev); sy.put("base", doc); sy.put("dirty", false); break }
            }
            sy.put("last", System.currentTimeMillis()); lastSync = System.currentTimeMillis(); err = ""; saveSY()
            if (known) onKnown?.invoke()
            return true
        } catch (e: Exception) {
            err = explain(e); sy.put("dirty", true); saveSY(); return false
        } finally {
            busy = false; lock.unlock()
            if (again) { again = false; mark() }
        }
    }
    /** Lo llama Store.save(): sube los cambios unos segundos después */
    fun mark() {
        if (quiet || !logged()) return
        sy.put("dirty", true)
        pending?.cancel()
        pending = scope.launch { delay(900); sync() }   // como la web publicada
    }

    /* ---------------- Cuenta ---------------- */

    suspend fun auth(signup: Boolean, email: String, pw: String): String? {
        if (!Regex("^\\S+@\\S+\\.\\S+$").matches(email)) return "Escribe un correo válido."
        if (pw.length < 6) return "La contraseña debe tener al menos 6 caracteres."
        return try {
            val body = JSONObject().put("email", email).put("password", pw)
            val d = raw(if (signup) "/auth/v1/signup" else "/auth/v1/token?grant_type=password", "POST", body, auth = false) as? JSONObject
            if (d == null || d.strOrNull("access_token") == null) return "OK:Cuenta creada. Abre el enlace que te hemos enviado por correo para confirmarla y luego pulsa «Entrar»."
            setSession(d); afterLogin(); null
        } catch (e: Exception) { explain(e) }
    }

    /** Tras entrar: primera vez en este dispositivo, se fusiona con lo que ya hay en la nube */
    suspend fun afterLogin(): Boolean {
        sy.remove("rev"); sy.remove("base"); saveSY()
        entering = true
        try {
            val ok = sync(); val u = user
            if (Store.photo == null && u != null && u.avatar.isNotEmpty()) { Store.photo = u.avatar; Store.save() }   // después de sincronizar: la foto de la cuenta manda
            try { withTimeoutOrNull(5000) { Social.checkName() } } catch (e: Exception) { }
            return ok
        } finally { entering = false }
    }

    /** Google desde la app: el ID token de Credential Manager se cambia por una sesión de Supabase */
    suspend fun googleIdToken(idToken: String, nonce: String): String? = try {
        val d = raw("/auth/v1/token?grant_type=id_token", "POST", JSONObject().put("provider", "google").put("id_token", idToken).put("nonce", nonce), auth = false) as? JSONObject
        if (d == null || d.strOrNull("access_token") == null) "Supabase no devolvió una sesión válida." else { setSession(d); afterLogin(); null }
    } catch (e: Exception) { "No se pudo iniciar sesión: " + explain(e) }

    fun googleUrl(): String = "$URL/auth/v1/authorize?provider=google&redirect_to=" + URLEncoder.encode("reelog://auth", "UTF-8")

    /** Supabase vuelve con reelog://auth#access_token=…&refresh_token=… (o #error_description=…). Devuelve "recovery", un error o null */
    suspend fun finishOAuth(frag: String): String? {
        val p = frag.substringAfter("#", frag.substringAfter("?", "")).split("&").mapNotNull { kv -> kv.split("=", limit = 2).takeIf { it.size == 2 }?.let { java.net.URLDecoder.decode(it[0], "UTF-8") to java.net.URLDecoder.decode(it[1], "UTF-8") } }.toMap()
        (p["error_description"] ?: p["error"])?.let { return "No se pudo entrar con Google: $it" }
        val at = p["access_token"] ?: return "No se pudo entrar."
        return try {
            val u = raw("/auth/v1/user", auth = false, headers = mapOf("Authorization" to "Bearer $at")) as JSONObject
            val exp = p["expires_at"]?.toLongOrNull() ?: (System.currentTimeMillis() / 1000 + (p["expires_in"]?.toLongOrNull() ?: 3600))
            setSession(JSONObject().put("access_token", at).put("refresh_token", p["refresh_token"].orEmpty()).put("expires_at", exp).put("user", u))
            if (p["type"] == "recovery") return "recovery"
            afterLogin(); null
        } catch (e: Exception) { explain(e) }
    }

    suspend fun forgot(email: String): String {
        if (!Regex("^\\S+@\\S+\\.\\S+$").matches(email.trim())) return "ERR:Escribe primero tu correo y vuelve a pulsar."
        return try {
            raw("/auth/v1/recover?redirect_to=" + URLEncoder.encode("reelog://auth", "UTF-8"), "POST", JSONObject().put("email", email.trim()), auth = false)
            "Si hay una cuenta con ese correo, te hemos enviado un enlace para elegir una contraseña nueva."
        } catch (e: Exception) { "ERR:" + explain(e) }
    }

    suspend fun newPassword(pw: String): String? {
        if (pw.length < 6) return "La contraseña debe tener al menos 6 caracteres."
        return try { sb("/auth/v1/user", "PUT", JSONObject().put("password", pw)); afterLogin(); null } catch (e: Exception) { explain(e) }
    }

    /** Cierra sesión: antes de borrar nada, todo lo pendiente tiene que estar en la nube */
    suspend fun logout(): String? {
        var ok = sync()
        for (i in 0 until 4) { if ((ok && !dirty) || err.isNotEmpty()) break; delay(500); ok = sync() }   // ya había otra en marcha o acaba de cambiar algo
        if (!ok || dirty) return "No se pudo guardar en tu cuenta. Conéctate a internet y vuelve a intentarlo"
        // Con la sincronización parada: una a medias podría devolver la biblioteca a este dispositivo o subirla ya vacía
        lock.withLock {
            pending?.cancel()
            try { raw("/auth/v1/logout?scope=local", "POST") } catch (e: Exception) { }   // solo este dispositivo
            sy = JSONObject(); saveSY(); readUser(); Social.clear()
            Store.load(JSONObject()); Store.persist(); Bus.bump()   // como la web: vuelve a la introducción, en «Guarda tu biblioteca»
        }
        return null
    }

    suspend fun deleteAccount(): String? = try {
        sb("/rest/v1/rpc/delete_my_account", "POST", JSONObject())
        pending?.cancel(); sy = JSONObject(); saveSY(); readUser(); err = ""; null
    } catch (e: Exception) {
        if ((e as? HttpError)?.status == 404) "No se pudo eliminar: falta actualizar la base de datos (supabase/schema.sql). Escríbenos y la borramos a mano." else explain(e)
    }
}
