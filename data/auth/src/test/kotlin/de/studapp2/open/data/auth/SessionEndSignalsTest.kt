// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.util.Log
import de.studapp2.open.core.connect.AccessRefusal
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * The session-end signals when nobody listens at the moment they are raised –
 * a refresh failing in a background worker, with no screen alive.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionEndSignalsTest {

    // The app's preferences files; they outlive an AuthService like the disk outlives a process.
    private val files = mutableMapOf<String, InMemoryPreferences>()
    private val context = mockk<Context> {
        every { getSharedPreferences(any(), any()) } answers { files.getOrPut(firstArg()) { InMemoryPreferences() } }
    }
    private val storage = mockk<TokenStorage>(relaxed = true)

    @BeforeEach
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>()) } returns 0
    }

    @AfterEach
    fun tearDown() = unmockkStatic(Log::class)

    /** An AuthService whose refresh request always answers [answer]. */
    private fun service(answer: RefreshResult = RefreshResult.Transient) =
        AuthService(context, storage) { _, _, _, _ -> answer }

    /** Ends the session as "expired": a 401 with no refresh possible. */
    private suspend fun AuthService.expire() {
        every { storage.getTokenUrl(ORG) } returns null
        forceRefresh(ORG, rejected = "access-1")
    }

    /** Ends the session as "revoked": the site refuses the refresh after a 401. */
    private suspend fun AuthService.revoke() {
        every { storage.getTokenUrl(ORG) } returns TOKEN_URL
        every { storage.getClientId(ORG) } returns CLIENT_ID
        every { storage.getRefreshToken(ORG) } returns "refresh"
        every { storage.hasValidAccessToken(ORG) } returns false
        forceRefresh(ORG, rejected = "access-1")
    }

    /** What [flow] delivers to a collector started now, until the test ends. */
    private fun TestScope.collect(flow: Flow<String>): List<String> {
        val received = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect { received += it } }
        return received
    }

    @Test
    fun `a signal raised with nobody listening reaches the next collector, once`() = runTest {
        val service = service()
        service.expire()

        val first = collect(service.sessionExpired)
        val later = collect(service.sessionExpired)

        assertEquals(listOf(ORG), first)
        assertEquals(emptyList<String>(), later)
    }

    @Test
    fun `a signal raised twice before anybody listens is handled once`() = runTest {
        val service = service()
        service.expire()
        service.expire()

        assertEquals(listOf(ORG), collect(service.sessionExpired))
    }

    @Test
    fun `collectors listening at the same time share one delivery`() = runTest {
        val service = service()
        val first = collect(service.sessionExpired)
        val second = collect(service.sessionExpired)

        service.expire()

        assertEquals(listOf(ORG), first + second)
    }

    @Test
    fun `a live collector gets every new end`() = runTest {
        val service = service()
        val received = collect(service.sessionExpired)

        service.expire()
        service.expire()

        assertEquals(listOf(ORG, ORG), received)
    }

    @Test
    fun `a signal outlives the process that raised it and is handled once after it`() = runTest {
        service().expire()

        // The next process: a new AuthService over the same files.
        val next = service()
        assertEquals(listOf(ORG), collect(next.sessionExpired))
        assertEquals(emptyList<String>(), collect(service().sessionExpired))
    }

    @Test
    fun `a revocation raised in the background keeps its reason`() = runTest {
        service(RefreshResult.Dead(401)).revoke()

        val next = service()
        val expired = collect(next.sessionExpired)
        val revoked = collect(next.sessionRevoked)

        assertEquals(listOf(ORG), revoked)
        assertEquals(emptyList<String>(), expired)
    }

    @Test
    fun `a refresh refused for the person's access raises that reason alone`() = runTest {
        for (refusal in AccessRefusal.entries) {
            files.clear()
            service(RefreshResult.Dead(401, refusal)).revoke()

            val next = service()
            val expected = { reason: AccessRefusal -> if (refusal == reason) listOf(ORG) else emptyList() }
            assertEquals(expected(AccessRefusal.BLOCKED), collect(next.accessBlocked), "$refusal")
            assertEquals(expected(AccessRefusal.PRIVILEGED), collect(next.accessPrivileged), "$refusal")
            assertEquals(expected(AccessRefusal.ATTESTATION_REQUIRED), collect(next.attestationRequired), "$refusal")
            assertEquals(expected(AccessRefusal.ATTESTATION_INVALID), collect(next.attestationInvalid), "$refusal")
            assertEquals(emptyList<String>(), collect(next.sessionRevoked), "$refusal")
            assertEquals(emptyList<String>(), collect(next.sessionExpired), "$refusal")
        }
    }

    @Test
    fun `a refusal counts only for the session its request was sent under`() = runTest {
        val service = service()
        val earlier = service.sessionStamp
        service.clearSession(ORG)
        service.storeNewSession {}
        val received = collect(service.accessBlocked)

        service.raiseAccessRefused(ORG, AccessRefusal.BLOCKED, earlier)
        assertEquals(emptyList<String>(), received)

        service.raiseAccessRefused(ORG, AccessRefusal.BLOCKED, service.sessionStamp)
        assertEquals(listOf(ORG), received)
    }

    @Test
    fun `a new session drops an end signalled for the one before`() = runTest {
        val service = service()
        service.expire()
        service.storeNewSession {}

        assertEquals(emptyList<String>(), collect(service.sessionExpired))
        assertEquals(emptyList<String>(), collect(service().sessionExpired))
    }

    @Test
    fun `a sign-out clears what is pending`() = runTest {
        val service = service(RefreshResult.Dead(401))
        service.revoke()
        service.clearAllSessions()

        assertEquals(emptyList<String>(), collect(service().sessionRevoked))
        assertEquals(emptyMap<String, Any>(), files.getValue(SessionEndSignals.FILE).entries)
    }

    @Test
    fun `a token store the keystore lost is signalled as expired`() = runTest {
        val tokens = TokenStorage(context) { _, onReset ->
            onReset()
            InMemoryPreferences()
        }
        val service = AuthService(context, tokens) { _, _, _, _ -> RefreshResult.Transient }

        tokens.getAccessToken(ORG)

        assertEquals(listOf(ORG), collect(service.sessionExpired))
    }

    private companion object {
        const val ORG = "studip.example.org"
        const val TOKEN_URL = "https://studip.example.org/token"
        const val CLIENT_ID = "client"
    }
}
