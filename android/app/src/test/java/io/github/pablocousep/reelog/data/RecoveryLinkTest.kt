package io.github.pablocousep.reelog.data

import org.junit.Assert.*
import org.junit.Test

class RecoveryLinkTest {
    @Test fun parsesSupabaseRecoveryFragment() {
        val link = RecoveryLink.parse(
            "reelog://auth#access_token=access123&refresh_token=refresh456&expires_in=3600&type=recovery"
        )
        assertNotNull(link)
        assertEquals("access123", link!!.accessToken)
        assertEquals("refresh456", link.refreshToken)
        assertTrue(link.expiresAt > System.currentTimeMillis() / 1000)
    }

    @Test fun rejectsOtherDeepLinksAndNonRecoveryTokens() {
        assertNull(RecoveryLink.parse("reelog://auth#access_token=a&refresh_token=b&type=signup"))
        assertNull(RecoveryLink.parse("https://example.com#access_token=a&refresh_token=b&type=recovery"))
        assertNull(RecoveryLink.parse("reelog://other#access_token=a&refresh_token=b&type=recovery"))
    }

    @Test fun rejectsMissingTokens() {
        assertNull(RecoveryLink.parse("reelog://auth#access_token=a&type=recovery"))
        assertNull(RecoveryLink.parse("reelog://auth#refresh_token=b&type=recovery"))
    }

    @Test fun rejectsExpiredRecoveryTokens() {
        assertNull(RecoveryLink.parse(
            "reelog://auth#access_token=a&refresh_token=b&expires_at=1&type=recovery"
        ))
    }

    @Test fun decodesEncodedTokenValues() {
        val link = RecoveryLink.parse(
            "reelog://auth#access_token=access%2Ftoken&refresh_token=refresh%2Btoken&type=recovery"
        )
        assertNotNull(link)
        assertEquals("access/token", link!!.accessToken)
        assertEquals("refresh+token", link.refreshToken)
    }

    @Test fun preservesLiteralPlusSignsInFragmentValues() {
        val link = RecoveryLink.parse(
            "reelog://auth#access_token=access+token&refresh_token=refresh+token&type=recovery"
        )
        assertNotNull(link)
        assertEquals("access+token", link!!.accessToken)
        assertEquals("refresh+token", link.refreshToken)
    }
}
