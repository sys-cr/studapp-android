// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.PendingConnectRequests
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationDisclaimer
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.data.jsonapi.JsonApiServerProblem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * Routing and the delegation to the shared teardown. What the teardown actually
 * wipes is covered against a real database in the instrumented
 * `LocalDatabaseWipeTest`, because a mocked database cannot show that a
 * wipe really happened.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {

    private val session = SessionState(
        orgId = "studip.example.org",
        loggedInAt = 1_000L,
        lastForegroundAt = 1_000L,
        jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
        orgDisplayName = "Universität Musterstadt",
    )

    @BeforeEach
    fun setup() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun teardown() = Dispatchers.resetMain()

    // A real flow: a relaxed SharedFlow mock cannot satisfy collect()'s Nothing contract.
    private val sessionExpiredFlow = MutableSharedFlow<String>()
    private val sessionRevokedFlow = MutableSharedFlow<String>()

    private val accessBlockedFlow = MutableSharedFlow<String>()
    private val accessPrivilegedFlow = MutableSharedFlow<String>()

    private fun authMock() = mockk<de.studapp2.open.data.auth.AuthService>(relaxed = true) {
        io.mockk.every { sessionExpired } returns sessionExpiredFlow
        io.mockk.every { sessionRevoked } returns sessionRevokedFlow
        io.mockk.every { accessBlocked } returns accessBlockedFlow
        io.mockk.every { accessPrivileged } returns accessPrivilegedFlow
    }

    private fun repoWith(current: SessionState?) = mockk<SessionStateRepository>(relaxed = true) {
        coEvery { observeSession() } returns MutableStateFlow(current)
        coEvery { currentSession() } returns current
    }

    private class FakeStoreHealth(
        private val readable: Boolean,
        private val resets: Boolean = true,
    ) : LocalStoreHealth(mockk(relaxed = true), { mockk(relaxed = true) }) {
        var resetCalls = 0
        override suspend fun isReadable() = readable
        override suspend fun reset(): Boolean {
            resetCalls++
            return resets
        }
    }

    private fun teardownMock() = mockk<TeardownRunner>(relaxed = true) {
        io.mockk.every { start(any(), any()) } returns kotlinx.coroutines.CompletableDeferred(emptyList())
    }

    private fun appPrefsMock() = mockk<de.studapp2.open.core.repository.AppPreferences>(relaxed = true)

    @Test
    fun `an unreadable database routes to the recovery screen, also when signed in`() = runTest {
        val vm = RootViewModel(
            repoWith(session),
            authMock(),
            teardownMock(),
            mockk(relaxed = true),
            appPrefsMock(),
            storeHealth = FakeStoreHealth(readable = false),
        )
        advanceUntilIdle()
        assertEquals(AppRoute.StoreUnavailable(StoreRecoveryPhase.Idle), vm.route.first { it !is AppRoute.Loading })
    }

    @Test
    fun `a start without a session drops the tokens of an unfinished sign-in`() = runTest {
        val auth = authMock()
        RootViewModel(repoWith(null), auth, teardownMock(), mockk(relaxed = true), appPrefsMock())
        advanceUntilIdle()
        coVerify(exactly = 1) { auth.discardUnfinishedSignIns() }
    }

    @Test
    fun `a session lost with its file wipes what is left of it`() = runTest {
        val repository = repoWith(null)
        coEvery { repository.wasDamaged() } returns true
        val teardown = teardownMock()
        RootViewModel(repository, authMock(), teardown, mockk(relaxed = true), appPrefsMock())
        advanceUntilIdle()
        io.mockk.verify(exactly = 1) { teardown.start(null, TeardownReason.SignOut) }
    }

    @Test
    fun `the connect screen waits until a lost session is wiped`() = runTest {
        val repository = repoWith(null)
        coEvery { repository.wasDamaged() } returns true
        assertWaitsForTheWipe(repository)
    }

    @Test
    fun `the connect screen waits until a session of an older app version is wiped`() = runTest {
        assertWaitsForTheWipe(repoWith(session.copy(orgId = "nord")))
    }

    private suspend fun TestScope.assertWaitsForTheWipe(repository: SessionStateRepository) {
        val wiped = CompletableDeferred<List<String>>()
        val teardown = mockk<TeardownRunner>(relaxed = true) {
            io.mockk.every { start(any(), any()) } returns wiped
        }
        val vm = RootViewModel(repository, authMock(), teardown, mockk(relaxed = true), appPrefsMock())
        val job = launch { vm.route.collect {} }
        advanceUntilIdle()
        assertEquals(AppRoute.Loading, vm.route.value)

        wiped.complete(emptyList())
        advanceUntilIdle()

        assertEquals(AppRoute.LoggedOut, vm.route.value)
        job.cancel()
    }

    @Test
    fun `the connect screen does not wait for the server to end an unfinished sign-in`() = runTest {
        val auth = authMock()
        coEvery { auth.discardUnfinishedSignIns() } coAnswers { awaitCancellation() }
        val vm = RootViewModel(repoWith(null), auth, teardownMock(), mockk(relaxed = true), appPrefsMock())
        val job = launch { vm.route.collect {} }
        advanceUntilIdle()

        assertEquals(AppRoute.LoggedOut, vm.route.value)
        job.cancel()
    }

    @Test
    fun `a session that is there or cannot be read keeps its tokens`() = runTest {
        val unreadable = repoWith(null)
        coEvery { unreadable.currentSession() } throws java.io.IOException("unreadable")
        listOf(repoWith(session), unreadable).forEach { repository ->
            val auth = authMock()
            val teardown = teardownMock()
            RootViewModel(repository, auth, teardown, mockk(relaxed = true), appPrefsMock())
            advanceUntilIdle()
            coVerify(exactly = 0) { auth.discardUnfinishedSignIns() }
            io.mockk.verify(exactly = 0) { teardown.start(any(), any()) }
        }
    }

    @Test
    fun `no screen opens before the database is checked`() = runTest {
        val checked = CompletableDeferred<Boolean>()
        val health = object : LocalStoreHealth(mockk(relaxed = true), { mockk(relaxed = true) }) {
            override suspend fun isReadable() = checked.await()
        }
        val vm = RootViewModel(
            repoWith(session),
            authMock(),
            teardownMock(),
            mockk(relaxed = true),
            appPrefsMock(),
            storeHealth = health,
        )
        backgroundScope.launch { vm.route.collect {} }
        advanceUntilIdle()
        assertEquals(AppRoute.Loading, vm.route.value)

        checked.complete(true)
        advanceUntilIdle()
        assertEquals(AppRoute.LoggedIn(session), vm.route.value)
    }

    @Test
    fun `recovery wipes the local data, deletes the database and restarts`() = runTest {
        val health = FakeStoreHealth(readable = false)
        val teardown = teardownMock()
        val vm = RootViewModel(
            repoWith(session),
            authMock(),
            teardown,
            mockk(relaxed = true),
            appPrefsMock(),
            storeHealth = health,
        )
        advanceUntilIdle()
        var restarted = false
        vm.recoverStore { restarted = true }
        advanceUntilIdle()
        io.mockk.verify { teardown.start(session.orgId, TeardownReason.EraseAll) }
        assertEquals(1, health.resetCalls)
        assertTrue(restarted)
    }

    @Test
    fun `a failed reset says so and does not restart`() = runTest {
        val vm = RootViewModel(
            repoWith(session),
            authMock(),
            teardownMock(),
            mockk(relaxed = true),
            appPrefsMock(),
            storeHealth = FakeStoreHealth(readable = false, resets = false),
        )
        advanceUntilIdle()
        var restarted = false
        vm.recoverStore { restarted = true }
        advanceUntilIdle()
        assertEquals(AppRoute.StoreUnavailable(StoreRecoveryPhase.Failed), vm.route.first { it !is AppRoute.Loading })
        assertFalse(restarted)
    }

    @Test
    fun `route is LoggedOut when no session is persisted`() = runTest {
        val vm = RootViewModel(repoWith(null), authMock(), mockk(relaxed = true), mockk(relaxed = true), appPrefsMock())
        advanceUntilIdle()
        assertInstanceOf(AppRoute.LoggedOut::class.java, vm.route.first { it !is AppRoute.Loading })
    }

    @Test
    fun `route is LoggedIn when a session is persisted`() = runTest {
        val vm = RootViewModel(
            repoWith(session),
            authMock(),
            mockk(relaxed = true),
            mockk(relaxed = true),
            appPrefsMock(),
        )
        advanceUntilIdle()
        assertInstanceOf(AppRoute.LoggedIn::class.java, vm.route.first { it !is AppRoute.Loading })
    }

    @Test
    fun `logout runs the shared teardown for the current org`() = runTest {
        val teardown = mockk<SessionTeardown>(relaxed = true)
        val vm = RootViewModel(
            repoWith(session),
            authMock(),
            TeardownRunner(teardown, this),
            mockk(relaxed = true),
            appPrefsMock(),
        )
        advanceUntilIdle()
        vm.logout()
        advanceUntilIdle()
        coVerify { teardown.run("studip.example.org") }
    }

    @Test
    fun `session expiry tears the session down like a logout`() = runTest {
        val teardown = mockk<SessionTeardown>(relaxed = true)
        RootViewModel(
            repoWith(session),
            authMock(),
            TeardownRunner(teardown, this),
            mockk(relaxed = true),
            appPrefsMock(),
        )
        advanceUntilIdle()
        sessionExpiredFlow.emit("studip.example.org")
        advanceUntilIdle()
        coVerify { teardown.run("studip.example.org") }
    }

    @Test
    fun `a session of the old site list is retired and its host offered again`() = runTest {
        val legacy = session.copy(orgId = "nord", jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1")
        val teardown = mockk<SessionTeardown>(relaxed = true)
        val organizations = mockk<de.studapp2.open.core.repository.OrganizationRepository>(relaxed = true)
        val pending = PendingConnectRequests()
        val runner = TeardownRunner(teardown, this)
        val vm = RootViewModel(repoWith(legacy), authMock(), runner, organizations, appPrefsMock(), pending)
        advanceUntilIdle()

        assertInstanceOf(AppRoute.LoggedOut::class.java, vm.route.first { it !is AppRoute.Loading })
        coVerify { teardown.run("nord") }
        coVerify(exactly = 0) { organizations.refreshOrganizations() }
        assertEquals(ConnectRequest("studip.example.org"), pending.suggestedHost.value)
        assertEquals(TeardownReason.SignOut, vm.teardownOutcome.value?.reason)
    }

    @Test
    fun `a current session refreshes its site once`() = runTest {
        val organizations = mockk<de.studapp2.open.core.repository.OrganizationRepository>(relaxed = true)
        RootViewModel(repoWith(session), authMock(), mockk(relaxed = true), organizations, appPrefsMock())
        advanceUntilIdle()
        coVerify(exactly = 1) { organizations.refreshOrganizations() }
    }

    @Test
    fun `a revoked session is wiped, explained and its host offered again`() = runTest {
        val teardown = mockk<SessionTeardown>(relaxed = true)
        val pending = PendingConnectRequests()
        val runner = TeardownRunner(teardown, this)
        val vm = RootViewModel(repoWith(session), authMock(), runner, mockk(relaxed = true), appPrefsMock(), pending)
        advanceUntilIdle()
        sessionRevokedFlow.emit("localhost:8032")
        advanceUntilIdle()

        coVerify { teardown.run("localhost:8032") }
        val expected = TeardownOutcome(TeardownReason.DeviceRemoved, emptyList(), "localhost:8032")
        assertEquals(expected, vm.teardownOutcome.value)
        assertEquals(ConnectRequest("localhost", 8032), pending.suggestedHost.value)
    }

    @Test
    fun `a refused account is signed out, told why and its host offered again`() = runTest {
        val cases = mapOf(
            accessBlockedFlow to TeardownReason.AccessBlocked,
            accessPrivilegedFlow to TeardownReason.AccessPrivileged,
        )
        for ((signal, reason) in cases) {
            val teardown = mockk<SessionTeardown>(relaxed = true)
            val pending = PendingConnectRequests()
            val runner = TeardownRunner(teardown, this)
            val vm =
                RootViewModel(repoWith(session), authMock(), runner, mockk(relaxed = true), appPrefsMock(), pending)
            advanceUntilIdle()
            signal.emit(session.orgId)
            advanceUntilIdle()

            coVerify { teardown.run(session.orgId) }
            assertEquals(TeardownOutcome(reason, emptyList(), session.orgId), vm.teardownOutcome.value)
            assertEquals(ConnectRequest("studip.example.org"), pending.suggestedHost.value)
            vm.acknowledgeTeardown()
            assertEquals(null, vm.teardownOutcome.value)
        }
    }

    @Test
    fun `a refusal of another site or without a session ends nothing`() = runTest {
        for (current in listOf(session, null)) {
            val teardown = teardownMock()
            RootViewModel(repoWith(current), authMock(), teardown, mockk(relaxed = true), appPrefsMock())
            advanceUntilIdle()
            accessBlockedFlow.emit("other.example.org")
            accessPrivilegedFlow.emit("other.example.org")
            advanceUntilIdle()
            io.mockk.verify(exactly = 0) { teardown.start(any(), any()) }
        }
    }

    private fun siteWith(disclaimer: OrganizationDisclaimer?, supportEmail: String? = null) = Organization(
        id = session.orgId,
        displayName = "Universität Musterstadt",
        shortTitle = "UMS",
        host = session.orgId,
        jsonApiBaseUrl = session.jsonApiBaseUrl,
        oauth2AuthorizeUrl = "https://studip.example.org/dispatch.php/api/oauth2/authorize",
        oauth2TokenUrl = "https://studip.example.org/jsonapi.php/v1/app-connect/token",
        oauth2ClientId = "7",
        oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
        iconUrl = null,
        webHomeUrl = null,
        supportEmail = supportEmail,
        disclaimer = disclaimer,
    )

    @Test
    fun `an operator notice waits until its version is confirmed and returns with a new one`() = runTest {
        val sites = MutableStateFlow(listOf(siteWith(OrganizationDisclaimer("Hinweis", "Notice", "v1"))))
        val confirmed = MutableStateFlow<String?>(null)
        val organizations = mockk<OrganizationRepository>(relaxed = true) {
            io.mockk.every { getOrganizations() } returns sites
        }
        val prefs = mockk<de.studapp2.open.core.repository.AppPreferences>(relaxed = true) {
            io.mockk.every { confirmedDisclaimerVersion(session.orgId) } returns confirmed
            coEvery { setConfirmedDisclaimerVersion(session.orgId, any()) } answers { confirmed.value = secondArg() }
        }
        val vm = RootViewModel(repoWith(session), authMock(), teardownMock(), organizations, prefs)
        backgroundScope.launch { vm.pendingDisclaimer.collect {} }
        advanceUntilIdle()
        assertEquals("v1", vm.pendingDisclaimer.value?.version)

        vm.confirmDisclaimer()
        advanceUntilIdle()
        assertEquals("v1", confirmed.value)
        assertEquals(null, vm.pendingDisclaimer.value)

        sites.value = listOf(siteWith(OrganizationDisclaimer("Neuer Hinweis", "New notice", "v2")))
        advanceUntilIdle()
        assertEquals("v2", vm.pendingDisclaimer.value?.version)
    }

    @Test
    fun `a notice that cannot be stored as confirmed still lets the person in`() = runTest {
        val organizations = mockk<OrganizationRepository>(relaxed = true) {
            io.mockk.every { getOrganizations() } returns
                MutableStateFlow(listOf(siteWith(OrganizationDisclaimer("Hinweis", "Notice", "v1"))))
        }
        val prefs = mockk<de.studapp2.open.core.repository.AppPreferences>(relaxed = true) {
            io.mockk.every { confirmedDisclaimerVersion(session.orgId) } returns MutableStateFlow(null)
            coEvery { setConfirmedDisclaimerVersion(any(), any()) } throws java.io.IOException("disk full")
        }
        val vm = RootViewModel(repoWith(session), authMock(), teardownMock(), organizations, prefs)
        backgroundScope.launch { vm.pendingDisclaimer.collect {} }
        advanceUntilIdle()

        vm.confirmDisclaimer()
        advanceUntilIdle()

        assertEquals(null, vm.pendingDisclaimer.value)
    }

    @Test
    fun `a problem is shown with the institution's support address until it is dismissed`() = runTest {
        val organizations = mockk<OrganizationRepository>(relaxed = true) {
            coEvery { getOrganizationById(session.orgId) } returns siteWith(null, supportEmail = "support@example.org")
        }
        val reporter = ServerProblemReporter { 0L }
        val vm = RootViewModel(
            repoWith(session),
            authMock(),
            teardownMock(),
            organizations,
            appPrefsMock(),
            serverProblems = reporter,
        )
        backgroundScope.launch { vm.serverProblem.collect {} }
        val problem = JsonApiServerProblem(500, null, "0011223344")
        reporter.report(problem)
        advanceUntilIdle()
        assertEquals(ServerProblemNotice(problem, "support@example.org"), vm.serverProblem.value)

        vm.dismissServerProblem()
        advanceUntilIdle()
        assertEquals(null, vm.serverProblem.value)
    }

    @Test
    fun `legacy sessions are told apart by their id`() {
        assertTrue(session.copy(orgId = "campus").isLegacy())
        val local = "http://localhost:8032/jsonapi.php/v1"
        assertTrue(session.copy(orgId = "dev-local", jsonApiBaseUrl = local).isLegacy())
        assertFalse(session.isLegacy())
        assertFalse(session.copy(orgId = "localhost:8032", jsonApiBaseUrl = local).isLegacy())
        // A site below a path keeps its session: the id names host and base path.
        val nested = "https://example.org/studip/jsonapi.php/v1"
        assertFalse(session.copy(orgId = "example.org/studip", jsonApiBaseUrl = nested).isLegacy())
        assertTrue(session.copy(orgId = "other.example.org/studip", jsonApiBaseUrl = nested).isLegacy())
    }

    @Test
    fun `a removed device below a path is offered again with its base path`() = runTest {
        val pending = PendingConnectRequests()
        val runner = TeardownRunner(mockk<SessionTeardown>(relaxed = true), this)
        RootViewModel(repoWith(session), authMock(), runner, mockk(relaxed = true), appPrefsMock(), pending)
        advanceUntilIdle()
        sessionRevokedFlow.emit("example.org/studip")
        advanceUntilIdle()
        assertEquals(ConnectRequest("example.org", basePath = "/studip"), pending.suggestedHost.value)
    }
}
