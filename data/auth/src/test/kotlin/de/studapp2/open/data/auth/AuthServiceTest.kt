// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.util.Log
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthServiceTest {

    private lateinit var storage: TokenStorage
    private lateinit var service: AuthService

    @BeforeEach
    fun setup() {
        storage = mockk(relaxed = true)
        service = AuthService(mockk<Context>(relaxed = true), storage)
    }

    @Test
    fun `a valid stored token is returned without a refresh`() = runTest {
        every { storage.hasValidAccessToken(ORG) } returns true
        every { storage.getAccessToken(ORG) } returns "access"

        assertEquals("access", service.getValidToken(ORG, TOKEN_URL, CLIENT_ID))
        verify(exactly = 0) { storage.getRefreshToken(any()) }
        coVerify(exactly = 0) { storage.saveTokens(any(), any(), any(), any()) }
    }

    @Test
    fun `an expired token without a refresh token yields null`() = runTest {
        every { storage.hasValidAccessToken(ORG) } returns false
        every { storage.getRefreshToken(ORG) } returns null

        assertNull(service.getValidToken(ORG, TOKEN_URL, CLIENT_ID))
        coVerify(exactly = 0) { storage.clearTokens(any()) }
    }

    @Test
    fun `without a stored oauth config the raw token is used`() = runTest {
        every { storage.getTokenUrl(ORG) } returns null
        every { storage.getClientId(ORG) } returns null
        every { storage.getAccessToken(ORG) } returns "legacy"

        assertEquals("legacy", service.getValidToken(ORG))
        verify(exactly = 0) { storage.hasValidAccessToken(any()) }
    }

    @Test
    fun `force refresh without oauth config signals an expired session`() = runTest {
        every { storage.getTokenUrl(ORG) } returns null
        val expired = async(UnconfinedTestDispatcher(testScheduler)) { service.sessionExpired.first() }

        assertNull(service.forceRefresh(ORG, rejected = "access-1"))
        assertEquals(ORG, expired.await())
    }

    @Test
    fun `force refresh without a refresh token signals an expired session`() = runTest {
        every { storage.getTokenUrl(ORG) } returns TOKEN_URL
        every { storage.getClientId(ORG) } returns CLIENT_ID
        every { storage.getRefreshToken(ORG) } returns null
        val expired = async(UnconfinedTestDispatcher(testScheduler)) { service.sessionExpired.first() }

        assertNull(service.forceRefresh(ORG, rejected = "access-1"))
        assertEquals(ORG, expired.await())
    }

    @Test
    fun `clearing a session removes that org's tokens locally`() = runTest {
        service.clearSession(ORG)
        coVerify(exactly = 1) { storage.clearTokens(ORG) }
    }

    @Test
    fun `clearing all sessions wipes every stored org`() = runTest {
        service.clearAllSessions()
        coVerify(exactly = 1) { storage.clearAll() }
    }

    @Test
    fun `signing out during a running refresh leaves no tokens behind`() = runTest {
        val tokens = statefulStorage()
        tokens[ORG] = "refresh-1"
        val requestSent = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<RefreshResult>()
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ ->
            requestSent.complete(Unit)
            answer.await()
        }

        val refresh = async { service.getValidToken(ORG, TOKEN_URL, CLIENT_ID) }
        requestSent.await()
        // Sign-out must not wait for the refresh request to come back.
        service.clearSession(ORG)
        service.clearAllSessions()
        answer.complete(RefreshResult.Success("access-2", "refresh-2", null))

        assertNull(refresh.await())
        assertTrue(tokens.isEmpty(), "a refresh answered after sign-out wrote tokens back: $tokens")
    }

    @Test
    fun `a caller that goes away during a refresh does not lose the new tokens`() = runTest {
        val tokens = statefulStorage()
        tokens[ORG] = "refresh-1"
        val requestSent = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<RefreshResult>()
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ ->
            requestSent.complete(Unit)
            answer.await()
        }

        val refresh = launch { service.getValidToken(ORG, TOKEN_URL, CLIENT_ID) }
        requestSent.await()
        refresh.cancel()
        testScheduler.runCurrent()
        val stoppedAtOnce = refresh.isCompleted
        val next = async { service.getValidToken(ORG, TOKEN_URL, CLIENT_ID) }
        testScheduler.runCurrent()
        answer.complete(RefreshResult.Success("access-2", "refresh-2", null))

        assertTrue(stoppedAtOnce, "sign-out waits for its callers, so they must not wait for the answer")
        // The next caller waits for the running refresh instead of starting another.
        assertEquals("access-2", withTimeout(1_000) { next.await() })
        assertEquals(mapOf(ORG to "refresh-2"), tokens.toMap())
    }

    @Test
    fun `signing out after the caller went away still drops the answer`() = runTest {
        val tokens = statefulStorage()
        tokens[ORG] = "refresh-1"
        val requestSent = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<RefreshResult>()
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ ->
            requestSent.complete(Unit)
            answer.await()
        }

        val refresh = launch { service.getValidToken(ORG, TOKEN_URL, CLIENT_ID) }
        requestSent.await()
        refresh.cancel()
        service.clearSession(ORG)
        answer.complete(RefreshResult.Success("access-2", "refresh-2", null))
        refresh.join()
        testScheduler.advanceUntilIdle()

        assertTrue(tokens.isEmpty(), "$tokens")
    }

    @Test
    fun `a sign-in is stored as a whole even when its screen goes away`() = runTest {
        val saving = CompletableDeferred<Unit>()
        val disk = CompletableDeferred<Unit>()
        var complete = false

        val signIn = launch {
            service.storeNewSession {
                saving.complete(Unit)
                disk.await()
                complete = true
            }
        }
        saving.await()
        signIn.cancel()
        disk.complete(Unit)
        signIn.join()

        assertTrue(complete)
    }

    @Test
    fun `a stale refresh result does not overwrite a newer login`() = runTest {
        val tokens = statefulStorage()
        tokens[ORG] = "refresh-old"
        val requestSent = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<RefreshResult>()
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ ->
            requestSent.complete(Unit)
            answer.await()
        }

        val refresh = async { service.getValidToken(ORG, TOKEN_URL, CLIENT_ID) }
        requestSent.await()
        service.clearSession(ORG)
        service.storeNewSession { storage.saveTokens(ORG, "access-new", "refresh-new", null) }
        answer.complete(RefreshResult.Success("access-stale", "refresh-stale", null))

        assertNull(refresh.await())
        assertEquals(mapOf(ORG to "refresh-new"), tokens.toMap())
    }

    @Test
    fun `a dead verdict for an ended session neither clears the next one nor expires it`() = runTest {
        val tokens = statefulStorage()
        tokens[ORG] = "refresh-old"
        val requestSent = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<RefreshResult>()
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ ->
            requestSent.complete(Unit)
            answer.await()
        }
        var expired = false
        val watcher = launch(UnconfinedTestDispatcher(testScheduler)) {
            service.sessionExpired.collect { expired = true }
        }

        val refresh = async { service.getValidToken(ORG, TOKEN_URL, CLIENT_ID) }
        requestSent.await()
        service.clearSession(ORG)
        service.storeNewSession { storage.saveTokens(ORG, "access-new", "refresh-new", null) }
        answer.complete(RefreshResult.Dead(500))

        assertNull(refresh.await())
        assertEquals(mapOf(ORG to "refresh-new"), tokens.toMap())
        assertFalse(expired, "the new session must not be signed out by the old one's verdict")
        watcher.cancel()
    }

    @Test
    fun `requests rejected together share a single refresh`() = runTest {
        val tokens = statefulStorage()
        tokens[ORG] = "refresh-1"
        var access: String? = "access-1"
        every { storage.getAccessToken(ORG) } answers { access }
        every { storage.hasValidAccessToken(ORG) } answers { access != "access-1" }
        every { storage.getTokenUrl(ORG) } returns TOKEN_URL
        every { storage.getClientId(ORG) } returns CLIENT_ID
        coEvery { storage.saveTokens(ORG, any(), any(), any()) } answers {
            access = secondArg()
            tokens[ORG] = thirdArg()
        }
        val answer = CompletableDeferred<RefreshResult>()
        var calls = 0
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ ->
            calls++
            answer.await()
        }

        val first = async { service.forceRefresh(ORG, rejected = "access-1") }
        val second = async { service.forceRefresh(ORG, rejected = "access-1") }
        testScheduler.runCurrent()
        answer.complete(RefreshResult.Success("access-2", "refresh-2", null))

        assertEquals("access-2", first.await())
        assertEquals("access-2", second.await())
        assertEquals(1, calls, "the refresh token was rotated once per rejected request")
    }

    @Test
    fun `a request rejected with the token before gets the one that replaced it`() = runTest {
        every { storage.getTokenUrl(ORG) } returns TOKEN_URL
        every { storage.getClientId(ORG) } returns CLIENT_ID
        every { storage.getAccessToken(ORG) } returns "access-2"
        every { storage.hasValidAccessToken(ORG) } returns true
        every { storage.getRefreshToken(ORG) } returns "refresh-2"
        var calls = 0
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ ->
            calls++
            RefreshResult.Success("access-3", "refresh-3", null)
        }

        assertEquals("access-2", service.forceRefresh(ORG, rejected = "access-1"))
        assertEquals(0, calls)
    }

    @Test
    fun `a refresh the site refuses clears the tokens and reports the revocation`() = runTest {
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>()) } returns 0
        val tokens = statefulStorage()
        tokens[ORG] = "refresh-1"
        every { storage.getTokenUrl(ORG) } returns TOKEN_URL
        every { storage.getClientId(ORG) } returns CLIENT_ID
        service = AuthService(mockk<Context>(relaxed = true), storage) { _, _, _, _ -> RefreshResult.Dead(401) }
        val revoked = async(UnconfinedTestDispatcher(testScheduler)) { service.sessionRevoked.first() }
        var expired = false
        val watcher = launch(UnconfinedTestDispatcher(testScheduler)) {
            service.sessionExpired.collect { expired = true }
        }

        assertNull(service.forceRefresh(ORG, rejected = "access-1"))

        assertEquals(ORG, revoked.await())
        assertFalse(expired, "a revocation is reported as such, not as a local expiry")
        assertTrue(tokens.isEmpty())
        watcher.cancel()
        unmockkStatic(Log::class)
    }

    /**
     * Backs the storage mock with a map of refresh tokens, so a test sees what
     * a write after sign-out would leave behind. Access tokens always count as
     * expired, so every token request goes through the refresh.
     */
    private fun statefulStorage(): MutableMap<String, String> {
        val tokens = java.util.concurrent.ConcurrentHashMap<String, String>()
        every { storage.hasValidAccessToken(any()) } returns false
        every { storage.getRefreshToken(any()) } answers { tokens[firstArg()] }
        coEvery { storage.saveTokens(any(), any(), any(), any()) } answers {
            val refresh = thirdArg<String?>()
            if (refresh != null) tokens[firstArg()] = refresh else tokens.remove(firstArg<String>())
        }
        coEvery { storage.clearTokens(any()) } answers { tokens.remove(firstArg<String>()) }
        coEvery { storage.clearAll() } answers { tokens.clear() }
        return tokens
    }

    private companion object {
        const val ORG = "org1"
        const val OTHER_ORG = "org2"
        const val TOKEN_URL = "https://example.org/token"
        const val CLIENT_ID = "client"
    }
}
