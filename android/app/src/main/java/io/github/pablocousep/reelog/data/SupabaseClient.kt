package io.github.pablocousep.reelog.data

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Cliente REST mínimo de Supabase. La clave publishable es pública; RLS sigue siendo
 * la frontera de seguridad. Nunca incluir service_role en el APK.
 */
class SupabaseClient(context: Context) {
    companion object {
        const val BASE_URL = "https://dyxuvlfmzaoeezchatlv.supabase.co"
        const val API_KEY = "sb_publishable_ik6VjA27fGUEToDn7c3nsw_hYrDJTl-"
        private const val PREFS = "reelog_native_auth"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val refreshMutex = Mutex()
    private val sessionLock = Any()

    data class Session(
        val accessToken: String,
        val refreshToken: String,
        val expiresAt: Long,
        val userId: String,
        val email: String?,
        val name: String?,
        val avatar: String?
    )

    fun session(): Session? {
        val token = prefs.getString("access_token", null) ?: return null
        val uid = prefs.getString("user_id", null) ?: return null
        return Session(token, prefs.getString("refresh_token", "").orEmpty(),
            prefs.getLong("expires_at", 0), uid, prefs.getString("email", null),
            prefs.getString("name", null), prefs.getString("avatar", null))
    }

    private fun saveSession(json: JSONObject): Session = synchronized(sessionLock) {
        val user = json.getJSONObject("user")
        val metadata = user.optJSONObject("user_metadata") ?: JSONObject()
        val expires = json.optLong("expires_at", System.currentTimeMillis() / 1000 + json.optLong("expires_in", 3600))
        prefs.edit()
            .putString("access_token", json.getString("access_token"))
            .putString("refresh_token", json.optString("refresh_token"))
            .putLong("expires_at", expires)
            .putString("user_id", user.getString("id"))
            .putString("email", user.optString("email"))
            .putString("name", metadata.optString("full_name", metadata.optString("name")))
            .putString("avatar", metadata.optString("avatar_url", metadata.optString("picture")))
            .apply()
        session()!!
    }

    /** Clears credentials only when they still belong to the session that failed or signed out. */
    private fun clearSessionIfCurrent(expected: Session) = synchronized(sessionLock) {
        val sameUser = prefs.getString("user_id", null) == expected.userId
        val sameRefreshToken = prefs.getString("refresh_token", null) == expected.refreshToken
        if (sameUser && sameRefreshToken) prefs.edit().clear().apply()
    }

    suspend fun signIn(email: String, password: String): Session = withContext(Dispatchers.IO) {
        saveSession(request("/auth/v1/token?grant_type=password", "POST",
            JSONObject().put("email", email).put("password", password), authenticated = false))
    }

    suspend fun signUp(email: String, password: String): JSONObject = withContext(Dispatchers.IO) {
        val response = request("/auth/v1/signup", "POST",
            JSONObject().put("email", email).put("password", password), authenticated = false)
        if (response.has("access_token")) saveSession(response)
        response
    }

    suspend fun signInWithGoogle(idToken: String, nonce: String): Session = withContext(Dispatchers.IO) {
        saveSession(request("/auth/v1/token?grant_type=id_token", "POST",
            JSONObject().put("provider", "google").put("id_token", idToken).put("nonce", nonce),
            authenticated = false))
    }

    suspend fun sendPasswordRecovery(email: String, redirectTo: String) = withContext(Dispatchers.IO) {
        val redirect = java.net.URLEncoder.encode(redirectTo, Charsets.UTF_8.name())
        request("/auth/v1/recover?redirect_to=$redirect", "POST",
            JSONObject().put("email", email.trim()), authenticated = false)
    }

    suspend fun restoreRecoverySession(accessToken: String, refreshToken: String, expiresAt: Long): Session =
        withContext(Dispatchers.IO) {
            require(accessToken.isNotBlank() && refreshToken.isNotBlank()) { "El enlace de recuperación no es válido." }
            val user = request("/auth/v1/user", authenticated = true, bearerToken = accessToken)
            saveSession(JSONObject().put("access_token", accessToken)
                .put("refresh_token", refreshToken).put("expires_at", expiresAt).put("user", user))
        }

    suspend fun updatePassword(password: String) = withContext(Dispatchers.IO) {
        require(password.length >= 6) { "La contraseña debe tener al menos 6 caracteres." }
        refreshIfNeeded() ?: error("El enlace de recuperación ha caducado. Solicita uno nuevo.")
        request("/auth/v1/user", "PUT", JSONObject().put("password", password), authenticated = true)
    }

    suspend fun refreshIfNeeded(): Session? = withContext(Dispatchers.IO) {
        // Supabase rotates refresh tokens. Serialize refreshes and re-read the session
        // after acquiring the lock so concurrent requests cannot reuse an old token.
        refreshMutex.withLock {
            val current = session() ?: return@withLock null
            if (current.expiresAt - 60 > System.currentTimeMillis() / 1000) return@withLock current
            try {
                val refreshed = request("/auth/v1/token?grant_type=refresh_token", "POST",
                    JSONObject().put("refresh_token", current.refreshToken), authenticated = false)
                synchronized(sessionLock) {
                    val latest = session()
                    if (latest == null || latest.userId != current.userId ||
                        latest.refreshToken != current.refreshToken) {
                        // A sign-out or a new login completed while the refresh request was in flight.
                        latest
                    } else {
                        saveSession(refreshed)
                    }
                }
            } catch (e: Exception) {
                // A temporary network/server failure must not erase a valid local session.
                // Only discard the exact session whose refresh token Supabase rejected.
                val reason = e.message.orEmpty().lowercase()
                if (reason.contains("invalid refresh token") ||
                    reason.contains("refresh_token_not_found") ||
                    reason.contains("refresh token not found")) {
                    clearSessionIfCurrent(current)
                }
                throw e
            }
        }
    }

    suspend fun loadLibrary(expectedUserId: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val current = refreshIfNeeded() ?: error("Inicia sesión para continuar.")
        require(expectedUserId == null || current.userId == expectedUserId) {
            "La cuenta activa cambió durante la sincronización."
        }
        val rows = request("/rest/v1/libraries?user_id=eq.${current.userId}&select=data,rev",
            "GET", authenticated = true, bearerToken = current.accessToken)
        val first = rows.optJSONArray("rows")?.optJSONObject(0)
        JSONObject().put("data", first?.optJSONObject("data") ?: JSONObject())
            .put("rev", if (first == null) JSONObject.NULL else first.optLong("rev"))
    }

    suspend fun saveLibrary(data: JSONObject, revision: Long?, expectedUserId: String? = null): Long = withContext(Dispatchers.IO) {
        val current = refreshIfNeeded() ?: error("Inicia sesión para continuar.")
        require(expectedUserId == null || current.userId == expectedUserId) {
            "La cuenta activa cambió durante la sincronización."
        }
        val now = java.time.Instant.now().toString()
        if (revision == null) {
            request("/rest/v1/libraries", "POST",
                JSONObject().put("user_id", current.userId).put("data", data)
                    .put("rev", 1).put("updated_at", now),
                authenticated = true, prefer = "return=minimal", bearerToken = current.accessToken)
            1L
        } else {
            val result = request("/rest/v1/libraries?user_id=eq.${current.userId}&rev=eq.$revision",
                "PATCH", JSONObject().put("data", data).put("rev", revision + 1)
                    .put("updated_at", now), authenticated = true, prefer = "return=representation",
                bearerToken = current.accessToken)
            if ((result.optJSONArray("rows")?.length() ?: 0) == 0) error("La biblioteca cambió en otro dispositivo. Vuelve a sincronizar.")
            revision + 1
        }
    }

    suspend fun request(path: String, method: String = "GET", body: JSONObject? = null,
                        authenticated: Boolean = true, prefer: String? = null,
                        bearerToken: String? = null): JSONObject =
        withContext(Dispatchers.IO) {
            requestBlocking(path, method, body, authenticated, prefer, bearerToken)
        }

    private fun requestBlocking(path: String, method: String, body: JSONObject? = null,
                                authenticated: Boolean = true, prefer: String? = null,
                                bearerToken: String? = null): JSONObject {
        val connection = (URL(BASE_URL + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("apikey", API_KEY)
            setRequestProperty("Content-Type", "application/json")
            if (authenticated) (bearerToken ?: session()?.accessToken)?.let {
                setRequestProperty("Authorization", "Bearer $it")
            }
            if (prefer != null) setRequestProperty("Prefer", prefer)
            if (body != null) {
                doOutput = true
                outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
        }
        val status: Int
        val raw: String
        try {
            status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        } finally {
            connection.disconnect()
        }
        if (status !in 200..299) {
            val detail = try { JSONObject(raw).optString("message",
                JSONObject(raw).optString("msg", JSONObject(raw).optString("error_description", raw))) }
                catch (_: Exception) { raw }
            error(detail.ifBlank { "Error de Supabase ($status)" })
        }
        if (raw.isBlank()) return JSONObject()
        return if (raw.trimStart().startsWith("[")) JSONObject().put("rows", org.json.JSONArray(raw))
            else JSONObject(raw)
    }

    /** Revoke the refresh session remotely when possible, but always clear local credentials.
     * Sign-out must still complete when the device is offline or Supabase is unavailable.
     */
    suspend fun signOut() = withContext(Dispatchers.IO) {
        refreshMutex.withLock {
            val current = session() ?: return@withLock
            try {
                if (current.accessToken.isNotBlank()) {
                    requestBlocking("/auth/v1/logout", "POST", authenticated = true,
                        bearerToken = current.accessToken)
                }
            } catch (_: Exception) {
                // Local sign-out is authoritative on this device; remote revocation is best effort.
            } finally {
                clearSessionIfCurrent(current)
            }
        }
    }
}
