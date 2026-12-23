// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import de.studapp2.open.core.domain.Organization
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

/** RFC 7009 at sign-out: only where the site names an endpoint, and never in the way of the local deletion. */
class TokenRevocationTest {

    private val storage = mockk<TokenStorage>(relaxed = true) {
        every { getRefreshToken(ORG) } returns "refresh-1"
    }
    private val calls = mutableListOf<Triple<String, String, String>>()

    private fun service(revoke: suspend (String, String, String) -> Boolean) = AuthService(
        context = mockk<Context>(relaxed = true),
        tokenStorage = storage,
        revokeCall = { url, clientId, token ->
            calls += Triple(url, clientId, token)
            revoke(url, clientId, token)
        },
        refreshCall = { _, _, _, _ -> RefreshResult.Transient },
    )

    private fun organization(revocationUrl: String?) = Organization(
        id = ORG,
        displayName = "Uni",
        shortTitle = "Uni",
        host = ORG,
        oauth2AuthorizeUrl = "https://$ORG/authorize",
        oauth2TokenUrl = "https://$ORG/token",
        oauth2ClientId = "7",
        oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
        iconUrl = null,
        webHomeUrl = null,
        oauth2RevocationUrl = revocationUrl,
    )

    @Test
    fun `the refresh token goes to the announced endpoint`() = runTest {
        assertTrue(service { _, _, _ -> true }.revokeRefreshToken(organization(REVOKE)))

        assertEquals(listOf(Triple(REVOKE, "7", "refresh-1")), calls)
    }

    @Test
    fun `without an endpoint nothing is sent`() = runTest {
        assertFalse(service { _, _, _ -> true }.revokeRefreshToken(organization(null)))

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `without a stored refresh token nothing is sent`() = runTest {
        every { storage.getRefreshToken(ORG) } returns null

        assertFalse(service { _, _, _ -> true }.revokeRefreshToken(organization(REVOKE)))

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `a refusal, an error or a silent site only report false`() = runTest {
        assertFalse(service { _, _, _ -> false }.revokeRefreshToken(organization(REVOKE)))
        assertFalse(service { _, _, _ -> throw IOException("offline") }.revokeRefreshToken(organization(REVOKE)))
        // Bounded: a site that never answers does not hold the sign-out up.
        assertFalse(service { _, _, _ -> awaitCancellation() }.revokeRefreshToken(organization(REVOKE)))
    }

    @Test
    fun `the form names the client, the token and its kind`() {
        assertEquals(
            "client_id=7&token=a%2Bb%2Fc%3D&token_type_hint=refresh_token",
            RevocationClient.form("7", "a+b/c="),
        )
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val REVOKE = "https://studip.example.org/jsonapi.php/v1/app-connect/revoke"
    }
}
