package io.github.pablocousep.reelog.data

import java.net.URI
import java.net.URLDecoder

/** Validates and extracts the recovery tokens delivered through reelog://auth. */
data class RecoveryLink(
    val accessToken: String,
    val refreshToken: String,
    val expiresAt: Long
) {
    companion object {
        fun parse(rawUri: String?): RecoveryLink? {
            if (rawUri.isNullOrBlank()) return null
            val uri = runCatching { URI(rawUri) }.getOrNull() ?: return null
            if (uri.scheme != "reelog" || uri.host != "auth") return null
            val fragment = uri.rawFragment ?: return null
            val values = fragment.split("&").mapNotNull { part ->
                val separator = part.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                val key = decode(part.substring(0, separator))
                val value = decode(part.substring(separator + 1))
                key to value
            }.toMap()
            if (values["type"] != "recovery") return null
            val access = values["access_token"]?.takeIf { it.isNotBlank() } ?: return null
            val refresh = values["refresh_token"]?.takeIf { it.isNotBlank() } ?: return null
            val expiresAt = values["expires_at"]?.toLongOrNull()
                ?: ((System.currentTimeMillis() / 1000) + (values["expires_in"]?.toLongOrNull() ?: 3600L))
            // Do not open the password-reset screen for a link whose access token
            // has already expired; Supabase would reject it on the next request.
            if (expiresAt <= System.currentTimeMillis() / 1000) return null
            return RecoveryLink(access, refresh, expiresAt)
        }

        // URLDecoder treats a literal '+' as a space, but URI fragments use
        // percent-encoding semantics. Preserve plus signs unless they are %2B.
        private fun decode(value: String): String =
            runCatching { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrDefault(value)
    }
}
