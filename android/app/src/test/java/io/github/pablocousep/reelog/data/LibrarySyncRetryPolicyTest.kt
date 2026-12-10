package io.github.pablocousep.reelog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySyncRetryPolicyTest {
    @Test fun retriesRevisionConflictsOnlyBeforeTheLastAttempt() {
        val conflict = IllegalStateException("La biblioteca cambió en otro dispositivo. Vuelve a sincronizar.")
        assertTrue(LibrarySyncRetryPolicy.shouldRetry(conflict, 0))
        assertTrue(LibrarySyncRetryPolicy.shouldRetry(conflict, 1))
        assertFalse(LibrarySyncRetryPolicy.shouldRetry(conflict, 2))
    }

    @Test fun retriesConcurrentFirstInsertButNotOtherErrors() {
        val insertConflict = IllegalStateException(
            "duplicate key value violates unique constraint \"libraries_pkey\""
        )
        assertTrue(LibrarySyncRetryPolicy.shouldRetry(insertConflict, 0))
        assertFalse(LibrarySyncRetryPolicy.shouldRetry(
            IllegalStateException("No hay conexión con Supabase."), 0
        ))
        assertFalse(LibrarySyncRetryPolicy.shouldRetry(
            IllegalStateException("No autorizado."), 0
        ))
    }

    @Test fun backoffIsShortAndBounded() {
        assertEquals(120L, LibrarySyncRetryPolicy.backoffMillis(0))
        assertEquals(240L, LibrarySyncRetryPolicy.backoffMillis(1))
        assertEquals(360L, LibrarySyncRetryPolicy.backoffMillis(2))
        assertEquals(360L, LibrarySyncRetryPolicy.backoffMillis(9))
    }
}
