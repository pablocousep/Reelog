package io.github.pablocousep.reelog

import org.junit.Assert.assertEquals
import org.junit.Test

class NotifierDateTest {
    @Test fun formatsOldReleaseDatesInSpanish() {
        assertEquals("5 mar de 2020", Notifier.fecha("2020-03-05"))
    }

    @Test fun leavesInvalidDatesReadable() {
        assertEquals("fecha-desconocida", Notifier.fecha("fecha-desconocida"))
    }
}
