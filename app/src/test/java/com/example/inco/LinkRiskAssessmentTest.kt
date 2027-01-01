package com.example.inco

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkRiskAssessmentTest {
    @Test
    fun safeHttpsUrlHasNoRiskFlags() {
        val result = assessLinkRisk("https://wikipedia.org")

        assertFalse(result.suspicious)
        assertEquals("not suspicious", result.verdict)
        assertTrue(result.reasons.isEmpty())
    }

    @Test
    fun httpUrlIsFlaggedForMissingHttps() {
        val result = assessLinkRisk("http://example.org")

        assertTrue(result.suspicious)
        assertTrue(result.reasons.any { it.contains("HTTPS") })
    }

    @Test
    fun loginKeywordAtWordBoundaryIsFlagged() {
        assertTrue(assessLinkRisk("https://secure-login.example").suspicious)
        assertFalse(assessLinkRisk("https://banking.example").suspicious)
    }

    @Test
    fun ipAddressAndAtSignAreFlagged() {
        assertTrue(assessLinkRisk("https://192.0.2.10/path").suspicious)
        assertTrue(assessLinkRisk("https://user@example.com").suspicious)
    }

    @Test
    fun invalidUrlIsFlagged() {
        val result = assessLinkRisk("not a URL")

        assertTrue(result.suspicious)
        assertEquals(null, result.domain)
    }
}
