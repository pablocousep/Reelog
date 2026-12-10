package io.github.pablocousep.reelog.data

import org.junit.Assert.assertThrows
import org.junit.Test

class SocialIdentifiersTest {
    @Test
    fun acceptsSupabaseUuidUserIds() {
        SocialIdentifiers.requireUserId("123e4567-e89b-42d3-a456-426614174000")
    }

    @Test
    fun rejectsQueryInjectionAndMalformedUserIds() {
        listOf(
            "",
            "not-a-uuid",
            "123e4567-e89b-42d3-a456-426614174000&select=*",
            "123e4567e89b42d3a456426614174000"
        ).forEach { value ->
            assertThrows(IllegalArgumentException::class.java) {
                SocialIdentifiers.requireUserId(value)
            }
        }
    }
}
