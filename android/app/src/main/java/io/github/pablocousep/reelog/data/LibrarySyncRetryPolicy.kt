package io.github.pablocousep.reelog.data

/** Retry policy limited to optimistic-concurrency conflicts; network/auth failures are not retried. */
internal object LibrarySyncRetryPolicy {
    const val MAX_ATTEMPTS = 3

    fun shouldRetry(error: Throwable, attempt: Int): Boolean {
        if (attempt !in 0 until MAX_ATTEMPTS - 1) return false
        val message = error.message.orEmpty().lowercase()
        return message.contains("la biblioteca cambió en otro dispositivo") ||
            message.contains("duplicate key value violates unique constraint") &&
            message.contains("libraries_pkey")
    }

    fun backoffMillis(attempt: Int): Long =
        120L * (attempt.coerceIn(0, MAX_ATTEMPTS - 1) + 1)
}
