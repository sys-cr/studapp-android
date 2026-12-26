// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.util.Log
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationAttestation
import de.studapp2.open.data.auth.attestation.DeviceAttestor
import de.studapp2.open.data.auth.attestation.FakeDeviceKeyProvider
import de.studapp2.open.data.auth.attestation.InMemoryKnownDeviceKeys
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.security.InvalidKeyException

/** A refresh at a site that insists on the device's signature. */
class RefreshProofTest {
    private val storage = mockk<TokenStorage>(relaxed = true) {
        every { hasValidAccessToken(ORG) } returns false
        every { getRefreshToken(ORG) } returns "refresh-1"
    }
    private val keys = FakeDeviceKeyProvider()
    private val known = InMemoryKnownDeviceKeys()
    private val sent = mutableListOf<List<String>>()

    /** The times of the proofs sent. */
    private val times = mutableListOf<Long>()
    private var clockOffset: Long? = null
    private val answers = ArrayDeque<RefreshResult>()

    private val service = AuthService(
        context = mockk<Context>(relaxed = true),
        tokenStorage = storage,
        refreshCall = { _, _, _, fields ->
            sent += fields.map { it.first }
            times += fields.filter { it.first == "device_proof_time" }.map { it.second.toLong() }
            answers.removeFirstOrNull() ?: RefreshResult.Success("access-2", "refresh-2", null)
        },
        organizationOf = { site },
        attestor = DeviceAttestor(keys, known, { "q2xsZW5nZQ" }, { clockOffset }, now = { NOW * 1_000 }),
    )

    @BeforeEach
    fun quietLog() {
        mockkStatic(Log::class)
        every { Log.i(any<String>(), any<String>()) } returns 0
        every { Log.w(any<String>(), any<String>()) } returns 0
    }

    @AfterEach
    fun restoreLog() = unmockkStatic(Log::class)

    private suspend fun connect() {
        val key = keys.newAlias(ORG)
        keys.createAttested(key, byteArrayOf(1))
        known.saveDeviceKey(ORG, key)
    }

    @Test
    fun `the proof carries the server's time once it is known`() = runTest {
        connect()
        clockOffset = -900

        assertEquals("access-2", service.getValidToken(ORG, TOKEN_URL, "7"))

        assertEquals(listOf(NOW - 900), times)
    }

    @Test
    fun `a proof refused for the device's clock is signed anew with the server's time`() = runTest {
        connect()
        answers += RefreshResult.Dead(400, AccessRefusal.ATTESTATION_INVALID, clockOffset = 600)

        assertEquals("access-2", service.getValidToken(ORG, TOKEN_URL, "7"))

        assertEquals(listOf(NOW, NOW + 600), times)
        coVerify(exactly = 0) { storage.clearTokens(any()) }
    }

    @Test
    fun `a proof refused although the clocks agree ends the session`() = runTest {
        connect()
        answers += RefreshResult.Dead(400, AccessRefusal.ATTESTATION_INVALID, clockOffset = 2)

        assertNull(service.getValidToken(ORG, TOKEN_URL, "7"))

        assertEquals(1, times.size)
        coVerify { storage.clearTokens(ORG) }
    }

    @Test
    fun `a keystore that is busy ends no session, and the next refresh works`() = runTest {
        connect()
        keys.signFailure = InvalidKeyException("busy")

        assertNull(service.getValidToken(ORG, TOKEN_URL, "7"))
        assertEquals(emptyList<List<String>>(), sent, "sent without the proof, the site would end the session")
        coVerify(exactly = 0) { storage.clearTokens(any()) }

        keys.signFailure = null
        assertEquals("access-2", service.getValidToken(ORG, TOKEN_URL, "7"))
        assertEquals("device_proof", sent.single().last())
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val NOW = 1_766_491_200L
        const val TOKEN_URL = "https://$ORG/jsonapi.php/v1/app-connect/token"
        val site = Organization(
            id = ORG,
            displayName = "Universität Musterstadt",
            shortTitle = "UMS",
            host = ORG,
            oauth2AuthorizeUrl = "https://$ORG/authorize",
            oauth2TokenUrl = TOKEN_URL,
            oauth2ClientId = "7",
            oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
            iconUrl = null,
            webHomeUrl = null,
            attestation = OrganizationAttestation(OrganizationAttestation.ENFORCE, "https://$ORG/c"),
        )
    }
}
