// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TokenPolicyTest {

    private val now = 1_000_000_000L

    @Test
    fun `a missing access token is never usable`() {
        assertFalse(isAccessTokenUsable(hasAccessToken = false, expiresAtMs = null, nowMs = now))
        assertFalse(isAccessTokenUsable(hasAccessToken = false, expiresAtMs = now + 3_600_000, nowMs = now))
    }

    @Test
    fun `a token without a known expiry counts as usable`() {
        assertTrue(isAccessTokenUsable(hasAccessToken = true, expiresAtMs = null, nowMs = now))
    }

    @Test
    fun `a token expiring well after the skew window is usable`() {
        val expiresAt = now + TOKEN_EXPIRY_SKEW_MS + 1
        assertTrue(isAccessTokenUsable(hasAccessToken = true, expiresAtMs = expiresAt, nowMs = now))
    }

    @Test
    fun `a token inside the skew window already needs a refresh`() {
        assertFalse(isAccessTokenUsable(hasAccessToken = true, expiresAtMs = now + TOKEN_EXPIRY_SKEW_MS, nowMs = now))
        assertFalse(isAccessTokenUsable(hasAccessToken = true, expiresAtMs = now + 1, nowMs = now))
    }

    @Test
    fun `an expired token is not usable`() {
        assertFalse(isAccessTokenUsable(hasAccessToken = true, expiresAtMs = now - 1, nowMs = now))
    }

    @Test
    fun `invalid grant is recognised only as a token error`() {
        assertTrue(isInvalidGrant(OAUTH_TYPE_TOKEN_ERROR, OAUTH_CODE_INVALID_GRANT))
        assertFalse(isInvalidGrant(OAUTH_TYPE_GENERAL_ERROR, OAUTH_CODE_INVALID_GRANT))
        assertFalse(isInvalidGrant(OAUTH_TYPE_TOKEN_ERROR, INVALID_CLIENT_CODE))
    }

    @Test
    fun `invalid grant and invalid client end the session`() {
        assertTrue(isDeadRefreshResponse(400, """{"error":"invalid_grant"}"""))
        assertTrue(isDeadRefreshResponse(401, """{"error":"invalid_client"}"""))
    }

    @Test
    fun `the stud ip error page naming the oauth error ends the session`() {
        // Production shape of templates/unhandled_exception.php.
        val page = "<div class=\"messagebox_details\"><ul><li>The refresh token is invalid.</li></ul></div>"
        assertTrue(isDeadRefreshResponse(500, page))
        assertTrue(isDeadRefreshResponse(500, "<li>Client authentication failed</li>"))
        assertTrue(isDeadRefreshResponse(500, "Houston … OAuthServerException::invalidRefreshToken"))
    }

    @Test
    fun `the recorded stud ip error pages end the session`() {
        // Recorded from a real instance, not written by hand.
        for (name in listOf("token-invalid-refresh-token", "token-invalid-client")) {
            val page = requireNotNull(javaClass.getResource("/server-responses/$name.html")) {
                "fixture $name.html missing"
            }.readText()
            assertTrue(isDeadRefreshResponse(500, page), name)
            assertFalse(isDeadRefreshResponse(503, page), name)
        }
    }

    @Test
    fun `the plugin's answer for a removed device ends the session`() {
        // Recorded answer of the app-connect token endpoint.
        val body = """{"error":"invalid_request","error_description":"The refresh token is invalid.",""" +
            """"hint":"Token has been revoked","message":"The refresh token is invalid."}"""
        assertTrue(isDeadRefreshResponse(401, body))
        assertTrue(isDeadRefreshResponse(400, body))
        assertFalse(isDeadRefreshResponse(502, body))
    }

    @Test
    fun `an outage page keeps the tokens`() {
        assertFalse(isDeadRefreshResponse(500, "<html><h1>Wartungsarbeiten</h1></html>"))
        assertFalse(isDeadRefreshResponse(502, "<html>Bad Gateway</html>"))
        assertFalse(isDeadRefreshResponse(503, "The refresh token is invalid."))
        assertFalse(isDeadRefreshResponse(400, """{"error":"invalid_request"}"""))
        assertFalse(isDeadRefreshResponse(500, ""))
    }

    private companion object {
        const val INVALID_CLIENT_CODE = 2001
    }
}
