// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import de.studapp2.open.core.domain.Organization
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

/** RFC 7009 at sign-out: only where the site names an endpoint, and never in the way of the local deletion. */
class TokenRevocationTest {

    private val storage = mockk<TokenStorage>(relaxed = true) {
        every { getRefreshToken(ORG) } returns "refresh-1"
        every { getRevocationUrl(ORG) } returns REVOKE
        every { getClientId(ORG) } returns "7"
    }
    private val calls = mutableListOf<Triple<String, String, String>>()

    private fun service(
        pairing: PairingCall = { _, _, _, _, _ -> error("no pairing expected") },
        refresh: RefreshCall = { _, _, _, _ -> RefreshResult.Transient },
        organization: Organization? = organization(REVOKE),
        revoke: suspend (String, String, String) -> Boolean = { _, _, _ -> true },
    ) = AuthService(
        context = mockk<Context>(relaxed = true),
        tokenStorage = storage,
        revokeCall = { url, clientId, token ->
            calls += Triple(url, clientId, token)
            revoke(url, clientId, token)
        },
        pairingCall = pairing,
        deviceName = { "Phone" },
        organizationOf = { organization },
        refreshCall = refresh,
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

    private suspend fun AuthService.signOut(): Boolean = revoke(clearSession(ORG))

    @Test
    fun `the refresh token goes to the endpoint stored with it`() = runTest {
        assertTrue(service(organization = null).signOut())

        assertEquals(listOf(Triple(REVOKE, "7", "refresh-1")), calls)
    }

    @Test
    fun `tokens stored without an endpoint go to the one of the site`() = runTest {
        every { storage.getRevocationUrl(ORG) } returns null

        assertTrue(service().signOut())

        assertEquals(listOf(Triple(REVOKE, "7", "refresh-1")), calls)
    }

    @Test
    fun `without an endpoint nothing is sent`() = runTest {
        every { storage.getRevocationUrl(ORG) } returns null

        assertFalse(service(organization = organization(null)).signOut())

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `without a stored refresh token nothing is sent`() = runTest {
        every { storage.getRefreshToken(ORG) } returns null

        assertFalse(service().signOut())

        assertTrue(calls.isEmpty())
    }

    @Test
    fun `a refusal, an error or a silent site only report false`() = runTest {
        assertFalse(service { _, _, _ -> false }.signOut())
        assertFalse(service { _, _, _ -> throw IOException("offline") }.signOut())
        // Bounded: a site that never answers does not hold the sign-out up.
        assertFalse(service { _, _, _ -> awaitCancellation() }.signOut())
    }

    @Test
    fun `signing out everywhere returns the session of every site`() = runTest {
        coEvery { storage.signedInOrgIds() } returns listOf(ORG)
        val service = service()

        service.clearAllSessions(ORG).forEach { service.revoke(it) }

        assertEquals(listOf(Triple(REVOKE, "7", "refresh-1")), calls)
        coVerify { storage.clearAll() }
    }

    @Test
    fun `tokens that cannot be read are deleted all the same`() = runTest {
        every { storage.getRefreshToken(ORG) } throws IllegalStateException("keystore")

        assertFalse(service().signOut())

        coVerify { storage.clearTokens(ORG) }
    }

    @Test
    fun `an abandoned pairing leaves a later one alone`() = runTest {
        var stored: String? = null
        every { storage.getRefreshToken(ORG) } answers { stored }
        coEvery { storage.saveSignIn(ORG, any()) } answers { stored = secondArg<StoredSignIn>().refreshToken }
        coEvery { storage.clearTokens(ORG) } answers { stored = null }
        val sent = CompletableDeferred<Unit>()
        val firstAnswer = CompletableDeferred<PairingResult>()
        val service = service(pairing = { _, _, code, _, _ ->
            if (code == "second") return@service PairingResult.Success("access-3", "refresh-3", null, null)
            sent.complete(Unit)
            firstAnswer.await()
        })

        val first = launch { service.redeemPairingCode(organization(REVOKE), "first") }
        sent.await()
        first.cancel()
        service.redeemPairingCode(organization(REVOKE), "second")
        firstAnswer.complete(PAIRED)
        first.join()

        assertEquals("refresh-3", stored)
        assertEquals(listOf("refresh-2"), calls.map { it.third })
    }

    @Test
    fun `a discarded sign-in is revoked and then deleted`() = runTest {
        service { _, _, _ -> true }.discardSession(organization(REVOKE))

        assertEquals(listOf(Triple(REVOKE, "7", "refresh-1")), calls)
        coVerify { storage.clearTokens(ORG) }
    }

    @Test
    fun `a pairing over stored tokens revokes the replaced ones`() = runTest {
        service(pairing = { _, _, _, _, _ -> PAIRED }) { _, _, _ -> true }
            .redeemPairingCode(organization(REVOKE), "code")

        assertEquals(listOf("refresh-1"), calls.map { it.third })
        coVerify { storage.saveSignIn(ORG, match { it.accessToken == "access-2" && it.refreshToken == "refresh-2" }) }
    }

    @Test
    fun `a pairing that cannot be stored is revoked`() = runTest {
        coEvery { storage.saveSignIn(any(), any()) } throws IOException("disk full")
        val service = service(pairing = { _, _, _, _, _ -> PAIRED }) { _, _, _ -> true }

        assertTrue(runCatching { service.redeemPairingCode(organization(REVOKE), "code") }.isFailure)

        assertEquals(listOf("refresh-2"), calls.map { it.third })
    }

    @Test
    fun `a pairing nobody waits for any more is revoked`() = runTest {
        var stored: String? = null
        every { storage.getRefreshToken(ORG) } answers { stored }
        coEvery { storage.saveSignIn(ORG, any()) } answers { stored = secondArg<StoredSignIn>().refreshToken }
        coEvery { storage.clearTokens(ORG) } answers { stored = null }
        val sent = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<PairingResult>()
        val service = service(pairing = { _, _, _, _, _ ->
            sent.complete(Unit)
            answer.await()
        }) { _, _, _ -> true }

        val pairing = launch { service.redeemPairingCode(organization(REVOKE), "code") }
        sent.await()
        pairing.cancel()
        answer.complete(PAIRED)
        pairing.join()

        assertEquals(listOf("refresh-2"), calls.map { it.third })
        assertNull(stored)
    }

    @Test
    fun `tokens refreshed after the sign-out are revoked`() = runTest {
        val sent = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<RefreshResult>()
        val service = service(refresh = { _, _, _, _ ->
            sent.complete(Unit)
            answer.await()
        }) { _, _, _ -> true }

        val refresh = async { service.getValidToken(ORG, "https://$ORG/token", "7") }
        sent.await()
        service.clearSession(ORG)
        answer.complete(RefreshResult.Success("access-2", "refresh-2", null))

        assertNull(refresh.await())
        assertEquals(listOf("refresh-2"), calls.map { it.third })
        coVerify(exactly = 0) { storage.saveTokens(any(), any(), any(), any()) }
    }

    @Test
    fun `tokens of a sign-in the app was quit in are deleted and revoked`() = runTest {
        coEvery { storage.signedInOrgIds() } returns listOf(ORG)

        service { _, _, _ -> true }.discardUnfinishedSignIns()

        coVerify { storage.clearTokens(ORG) }
        assertEquals(listOf(Triple(REVOKE, "7", "refresh-1")), calls)
    }

    @Test
    fun `a sign-in of this process is not taken for an unfinished one`() = runTest {
        coEvery { storage.signedInOrgIds() } returns listOf(ORG)
        val service = service(pairing = { _, _, _, _, _ -> PAIRED }) { _, _, _ -> true }
        service.redeemPairingCode(organization(REVOKE), "code")

        service.discardUnfinishedSignIns()

        coVerify(exactly = 0) { storage.clearTokens(ORG) }
    }

    @Test
    fun `the form names the client, the token and its kind`() {
        assertEquals(
            "client_id=7&token=a%2Bb%2Fc%3D&token_type_hint=refresh_token",
            RevocationClient.form("7", "a+b/c="),
        )
    }

    private companion object {
        val PAIRED = PairingResult.Success("access-2", "refresh-2", null, null)
        const val ORG = "studip.example.org"
        const val REVOKE = "https://studip.example.org/jsonapi.php/v1/app-connect/revoke"
    }
}
