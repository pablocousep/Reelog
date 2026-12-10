package io.github.pablocousep.reelog

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationGenerationTest {
    @Test fun activeRunRemainsValidUntilAccountStateIsCleared() {
        val generation = NotificationGeneration()
        val run = generation.snapshot()

        assertTrue(generation.isCurrent(run))
        generation.invalidate()
        assertFalse(generation.isCurrent(run))
    }

    @Test fun aNewRunUsesTheNewAccountGeneration() {
        val generation = NotificationGeneration()
        val oldRun = generation.snapshot()
        generation.invalidate()
        val newRun = generation.snapshot()

        assertFalse(generation.isCurrent(oldRun))
        assertTrue(generation.isCurrent(newRun))
    }
}
