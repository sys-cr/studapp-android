// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import de.studapp2.open.core.auth.AuthGateway
import de.studapp2.open.core.auth.InvalidGrantException
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.connect.AccessRefusedException
import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.DeviceRegistrar
import de.studapp2.open.core.connect.DiscoveryOutcome
import de.studapp2.open.core.connect.InstanceDiscovery
import de.studapp2.open.core.connect.PairingException
import de.studapp2.open.core.connect.PairingFailure
import de.studapp2.open.core.connect.PendingConnectRequests
import de.studapp2.open.core.connect.RegistrationOutcome
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.SessionStateRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val asked = mutableListOf<ConnectRequest>()
    private var answer: DiscoveryOutcome = DiscoveryOutcome.Found(site(), "\"e1\"")

    /** Hosts whose discovery waits for the test, as on a slow connection. */
    private val slow = mutableMapOf<String, CompletableDeferred<DiscoveryOutcome>>()
    private val discovery = object : InstanceDiscovery {
        override suspend fun discover(request: ConnectRequest, knownEtag: String?): DiscoveryOutcome {
            asked += request
            // Answers even after a cancellation, the worst case for the caller.
            return slow[request.host]?.let { withContext(NonCancellable) { it.await() } } ?: answer
        }
    }
    private val auth = mockk<AuthGateway>(relaxed = true) {
        coEvery { redeemPairingCode(any(), any()) } returns null
    }
    private val confirmed = mutableListOf<Pair<String, String>>()
    private var registration = RegistrationOutcome.Registered
    private val registered = mutableListOf<Organization>()
    private val registrar = DeviceRegistrar { org ->
        registered += org
        registration
    }
    private val organizations = mockk<OrganizationRepository>(relaxed = true)
    private val sessions = mockk<SessionStateRepository>(relaxed = true)
    private val pending = PendingConnectRequests()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        debug: Boolean = false,
        savedState: SavedStateHandle = SavedStateHandle(),
        name: String? = "Ada Lovelace",
    ): ConnectViewModel = ConnectViewModel(
        discovery = discovery,
        authGateway = auth,
        registrar = registrar,
        organizations = organizations,
        sessionRepository = sessions,
        pendingConnect = pending,
        accountName = { name },
        confirmNotice = { siteId, version ->
            coVerify(exactly = 0) { sessions.save(any()) }
            confirmed += siteId to version
        },
        debugBuild = debug,
        savedState = savedState,
        now = { 1_700_000_000_000 },
    ).also { advanceUntilIdle() }

    @Test
    fun `a typed address is looked up and waits for confirmation`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.updateAddress(" https://StudIP.example.org/ ")
        vm.submitAddress()
        assertEquals(ConnectStep.Discovering("studip.example.org"), vm.step.value)
        advanceUntilIdle()

        assertEquals(listOf(ConnectRequest("studip.example.org")), asked)
        assertEquals(ConnectStep.Confirm(site(), canPair = false), vm.step.value)
        coVerify(exactly = 0) { organizations.save(any(), any()) }
        coVerify(exactly = 0) { sessions.save(any()) }
    }

    @Test
    fun `a typed address below a path asks the discovery below it`() = runTest(dispatcher) {
        for (input in listOf("example.org/studip", " https://Example.org/studip/ ")) {
            asked.clear()
            val vm = viewModel()
            vm.updateAddress(input)
            vm.submitAddress()
            assertEquals(ConnectStep.Discovering("example.org/studip"), vm.step.value, input)
            assertEquals("example.org/studip", vm.address.value)
            advanceUntilIdle()
            assertEquals(listOf(ConnectRequest("example.org", basePath = "/studip")), asked, input)
        }
    }

    @Test
    fun `an invalid address says why and asks nothing`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.submitAddress()
        assertEquals(ConnectStep.Address(R.string.connect_error_address_empty), vm.step.value)
        vm.updateAddress("studip.example.org/path/")
        vm.updateAddress("studip.example.org//path")
        vm.submitAddress()
        assertEquals(ConnectStep.Address(R.string.connect_error_address_invalid), vm.step.value)
        vm.updateAddress("studip.example.org/st%20udip")
        vm.submitAddress()
        assertEquals(ConnectStep.Address(R.string.connect_error_address_invalid), vm.step.value)
        vm.updateAddress("http://studip.example.org")
        vm.submitAddress()
        assertEquals(ConnectStep.Address(R.string.connect_error_address_https), vm.step.value)
        vm.updateAddress("localhost:8032")
        vm.submitAddress()
        assertEquals(ConnectStep.Address(R.string.connect_error_address_invalid), vm.step.value)
        assertTrue(asked.isEmpty())
    }

    @Test
    fun `the local test server is accepted in debug builds only`() = runTest(dispatcher) {
        val vm = viewModel(debug = true)
        vm.updateAddress("http://localhost:8032")
        vm.submitAddress()
        advanceUntilIdle()
        assertEquals(listOf(ConnectRequest("localhost", 8032)), asked)
    }

    @Test
    fun `discovery failures return to the address with a reason`() = runTest(dispatcher) {
        val cases = mapOf(
            DiscoveryOutcome.NotEnabled to R.string.connect_error_not_enabled,
            DiscoveryOutcome.UpdateRequired to R.string.connect_error_update_required,
            DiscoveryOutcome.Invalid("oauth2.tokenEndpoint") to R.string.connect_error_invalid_discovery,
            DiscoveryOutcome.Unreachable to R.string.connect_error_network,
            DiscoveryOutcome.Failed(500) to R.string.connect_error_generic,
        )
        val vm = viewModel()
        for ((outcome, error) in cases) {
            answer = outcome
            vm.updateAddress("studip.example.org")
            vm.submitAddress()
            advanceUntilIdle()
            val requestable = outcome == DiscoveryOutcome.NotEnabled || outcome is DiscoveryOutcome.Invalid
            val host = "studip.example.org".takeIf { requestable }
            assertEquals(ConnectStep.Address(error, host), vm.step.value, "for $outcome")
        }
    }

    @Test
    fun `a connect link with a code is confirmed, redeemed and names the account`() = runTest(dispatcher) {
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()

        assertNull(pending.request.value)
        // The discovery is asked without the code.
        assertEquals(listOf(ConnectRequest("studip.example.org")), asked)
        assertEquals(ConnectStep.Confirm(site(), canPair = true), vm.step.value)
        coVerify(exactly = 0) { auth.redeemPairingCode(any(), any()) }

        vm.connectWithCode()
        advanceUntilIdle()

        coVerify { auth.redeemPairingCode(site(), CODE) }
        coVerify { organizations.save(site(), "\"e1\"") }
        assertEquals(ConnectStep.Connected(site(), "Ada Lovelace"), vm.step.value)
        assertTrue(registered.isEmpty(), "pairing registers the device itself")

        val saved = slot<SessionState>()
        coEvery { sessions.save(capture(saved)) } returns Unit
        vm.finish()
        advanceUntilIdle()
        assertEquals("studip.example.org", saved.captured.orgId)
        assertEquals(site().jsonApiBaseUrl, saved.captured.jsonApiBaseUrl)
        assertEquals(1_700_000_000L, saved.captured.loggedInAt)
    }

    @Test
    fun `a notice confirmed with the code is kept when the session starts, not before`() = runTest(dispatcher) {
        coEvery { auth.redeemPairingCode(any(), any()) } returns "3f2a9c1b7d40"
        val vm = viewModel()
        vm.start(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.connectWithCode()
        advanceUntilIdle()
        assertEquals(ConnectStep.Connected(site(), "Ada Lovelace", "3f2a9c1b7d40"), vm.step.value)
        assertTrue(confirmed.isEmpty(), "the connection can still be left")

        vm.finish()
        advanceUntilIdle()
        assertEquals(listOf("studip.example.org" to "3f2a9c1b7d40"), confirmed)
        coVerify(exactly = 1) { sessions.save(any()) }
    }

    @Test
    fun `without a confirmed notice, or with a connection left behind, nothing is kept`() = runTest(dispatcher) {
        // Left after the code was redeemed, then signed in with the browser instead.
        coEvery { auth.redeemPairingCode(any(), any()) } returns "3f2a9c1b7d40"
        val vm = viewModel()
        vm.start(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.connectWithCode()
        advanceUntilIdle()
        vm.back()
        signInAndReturn(vm)
        vm.finish()
        advanceUntilIdle()
        assertTrue(confirmed.isEmpty())

        coEvery { auth.redeemPairingCode(any(), any()) } returns null
        vm.start(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.connectWithCode()
        advanceUntilIdle()
        vm.finish()
        advanceUntilIdle()
        assertTrue(confirmed.isEmpty())
        coVerify(exactly = 2) { sessions.save(any()) }
    }

    @Test
    fun `a scanned landing page URL starts the same way, foreign codes are refused`() = runTest(dispatcher) {
        val vm = viewModel()
        assertFalse(vm.onScanned("https://www.example.org/"))
        assertFalse(vm.onScanned("WIFI:S:x;;"))
        assertTrue(asked.isEmpty())
        assertTrue(vm.onScanned("https://studip.example.org/plugins.php/appconnect/get#p=${CODE.lowercase()}"))
        advanceUntilIdle()
        assertEquals(ConnectStep.Confirm(site(), canPair = true), vm.step.value)
    }

    @Test
    fun `an expired or used code offers the browser sign-in`() = runTest(dispatcher) {
        coEvery { auth.redeemPairingCode(any(), any()) } throws PairingException(PairingFailure.CodeRejected)
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.connectWithCode()
        advanceUntilIdle()

        assertEquals(ConnectStep.Confirm(site(), canPair = false), vm.step.value)
        val message = vm.message.value!!
        assertEquals(R.string.connect_code_rejected_body, message.bodyRes)
        coVerify(exactly = 0) { organizations.save(any(), any()) }

        vm.signInWithBrowser()
        assertNull(vm.message.value)
        assertEquals(site(), vm.authRequest.value)
    }

    @Test
    fun `a refused account ends the attempt with the reason and no retry`() = runTest(dispatcher) {
        val expected = mapOf(
            AccessRefusal.BLOCKED to R.string.connect_access_blocked_body,
            AccessRefusal.PRIVILEGED to R.string.connect_access_privileged_body,
        )
        for ((refusal, body) in expected) {
            // By code.
            coEvery { auth.redeemPairingCode(any(), any()) } throws AccessRefusedException(refusal)
            val byCode = viewModel()
            byCode.start(ConnectRequest("studip.example.org", code = CODE))
            advanceUntilIdle()
            byCode.connectWithCode()
            advanceUntilIdle()
            assertRefused(byCode, body)

            // In the browser, refused at the code exchange.
            coEvery { auth.completeAuthorization(any(), any()) } throws AccessRefusedException(refusal)
            val byBrowser = viewModel()
            signInAndReturn(byBrowser)
            assertRefused(byBrowser, body)
            assertNull(byBrowser.authorizing.value)
            assertTrue(registered.isEmpty())
        }
    }

    @Test
    fun `an account refused at the device registration gets no retry either`() = runTest(dispatcher) {
        registration = RegistrationOutcome.AccessBlocked
        val vm = viewModel()
        signInAndReturn(vm)
        assertRefused(vm, R.string.connect_access_blocked_body)

        registration = RegistrationOutcome.AccessPrivileged
        signInAndReturn(vm)
        assertRefused(vm, R.string.connect_access_privileged_body)

        registration = RegistrationOutcome.AttestationRequired
        signInAndReturn(vm)
        assertRefused(vm, R.string.connect_attestation_required_body)
        coVerify(exactly = 3) { auth.discardSession(site()) }
    }

    private fun TestScope.signInAndReturn(vm: ConnectViewModel) = with(vm) {
        start(ConnectRequest("studip.example.org"))
        advanceUntilIdle()
        signInWithBrowser()
        authRequestConsumed()
        onAuthResult(mockk())
        advanceUntilIdle()
    }

    private fun assertRefused(vm: ConnectViewModel, bodyRes: Int) {
        assertEquals(ConnectStep.Address(), vm.step.value)
        assertEquals(bodyRes, vm.message.value?.bodyRes)
        coVerify { auth.discardSession(site()) }
        coVerify(exactly = 0) { organizations.save(any(), any()) }
    }

    @Test
    fun `a site that cannot be stored leads back to the confirmation`() = runTest(dispatcher) {
        coEvery { organizations.save(any(), any()) } throws IllegalStateException("disk full")
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()

        vm.connectWithCode()
        advanceUntilIdle()

        assertEquals(ConnectStep.Confirm(site(), canPair = false), vm.step.value)
        assertEquals(R.string.connect_error_sign_in_failed, vm.message.value?.bodyRes)
    }

    @Test
    fun `an attempt that is stopped does not stay connecting`() = runTest(dispatcher) {
        coEvery { auth.redeemPairingCode(any(), any()) } throws CancellationException("signed out")
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()

        vm.connectWithCode()
        advanceUntilIdle()

        assertEquals(ConnectStep.Confirm(site(), canPair = false), vm.step.value)
    }

    @Test
    fun `a session that cannot be stored is said, and opening the app can be tried again`() = runTest(dispatcher) {
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.connectWithCode()
        advanceUntilIdle()
        coEvery { sessions.save(any()) } throws IOException("disk full")

        vm.finish()
        advanceUntilIdle()

        assertInstanceOf(ConnectStep.Connected::class.java, vm.step.value)
        assertEquals(R.string.connect_error_generic, vm.message.value?.bodyRes)
    }

    @Test
    fun `a retry or giving up that fails leaves a choice`() = runTest(dispatcher) {
        registration = RegistrationOutcome.Failed
        coEvery { auth.discardSession(any()) } throws IOException("keystore")
        val vm = viewModel()
        signInAndReturn(vm)
        assertEquals(ConnectStep.RegistrationFailed(site()), vm.step.value)

        registration = RegistrationOutcome.Registered
        coEvery { organizations.save(any(), any()) } throws IllegalStateException("disk full")
        vm.retryRegistration()
        advanceUntilIdle()
        assertEquals(ConnectStep.RegistrationFailed(site()), vm.step.value)

        vm.abandonRegistration()
        advanceUntilIdle()
        assertEquals(ConnectStep.Confirm(site(), canPair = false), vm.step.value)
    }

    @Test
    fun `a slow-down keeps the code for a later try`() = runTest(dispatcher) {
        coEvery { auth.redeemPairingCode(any(), any()) } throws PairingException(PairingFailure.SlowDown)
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.connectWithCode()
        advanceUntilIdle()
        assertEquals(ConnectStep.Confirm(site(), canPair = true), vm.step.value)
        assertEquals(R.string.connect_error_slow_down, vm.message.value?.bodyRes)
    }

    @Test
    fun `a code for a site without pairing leads to the browser sign-in`() = runTest(dispatcher) {
        answer = DiscoveryOutcome.Found(site(pairing = false), null)
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        assertEquals(ConnectStep.Confirm(site(pairing = false), canPair = false), vm.step.value)
        assertEquals(R.string.connect_pairing_off_body, vm.message.value?.bodyRes)
        vm.connectWithCode()
        advanceUntilIdle()
        coVerify(exactly = 0) { auth.redeemPairingCode(any(), any()) }
    }

    @Test
    fun `browser sign-in registers the device before the site is kept`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.start(ConnectRequest("studip.example.org"))
        advanceUntilIdle()
        vm.signInWithBrowser()
        assertEquals(site(), vm.authRequest.value)
        vm.authRequestConsumed()
        assertEquals(site(), vm.authorizing.value)

        val result = mockk<Intent>()
        vm.onAuthResult(result)
        advanceUntilIdle()

        coVerify { auth.completeAuthorization(site(), result) }
        assertEquals(listOf(site()), registered)
        coVerify { organizations.save(site(), "\"e1\"") }
        assertEquals(ConnectStep.Connected(site(), "Ada Lovelace"), vm.step.value)
        assertNull(vm.authorizing.value)
    }

    @Test
    fun `an already registered sign-in counts, a failed registration can be retried or dropped`() =
        runTest(dispatcher) {
            val vm = viewModel(name = null)
            vm.start(ConnectRequest("studip.example.org"))
            advanceUntilIdle()
            vm.signInWithBrowser()
            vm.authRequestConsumed()
            registration = RegistrationOutcome.Failed
            vm.onAuthResult(mockk())
            advanceUntilIdle()
            assertEquals(ConnectStep.RegistrationFailed(site()), vm.step.value)
            coVerify(exactly = 0) { organizations.save(any(), any()) }

            registration = RegistrationOutcome.AlreadyRegistered
            vm.retryRegistration()
            advanceUntilIdle()
            assertEquals(ConnectStep.Connected(site(), null), vm.step.value)

            registration = RegistrationOutcome.Failed
            vm.back()
            vm.start(ConnectRequest("studip.example.org"))
            advanceUntilIdle()
            vm.signInWithBrowser()
            vm.authRequestConsumed()
            vm.onAuthResult(mockk())
            advanceUntilIdle()
            vm.abandonRegistration()
            advanceUntilIdle()
            coVerify { auth.discardSession(site()) }
            assertEquals(ConnectStep.Confirm(site(), canPair = false), vm.step.value)
        }

    @Test
    fun `leaving a failed registration drops the sign-in before the next attempt`() = runTest(dispatcher) {
        registration = RegistrationOutcome.Failed
        val vm = viewModel()
        signInAndReturn(vm)
        assertEquals(ConnectStep.RegistrationFailed(site()), vm.step.value)
        val dropped = CompletableDeferred<Unit>()
        coEvery { auth.discardSession(site()) } coAnswers { dropped.await() }

        vm.back()
        vm.start(ConnectRequest("studip.example.org"))
        advanceUntilIdle()

        coVerify(exactly = 1) { auth.discardSession(site()) }
        assertEquals(ConnectStep.Discovering("studip.example.org"), vm.step.value)
        dropped.complete(Unit)
        advanceUntilIdle()
        assertEquals(ConnectStep.Confirm(site(), canPair = false), vm.step.value)
    }

    @Test
    fun `a cancelled or failed browser sign-in keeps nothing`() = runTest(dispatcher) {
        coEvery { auth.completeAuthorization(any(), any()) } throws InvalidGrantException()
        val vm = viewModel()
        vm.start(ConnectRequest("studip.example.org"))
        advanceUntilIdle()
        vm.signInWithBrowser()
        vm.authRequestConsumed()
        vm.onAuthResult(null)
        assertNull(vm.authorizing.value)

        vm.signInWithBrowser()
        vm.authRequestConsumed()
        vm.onAuthResult(mockk())
        advanceUntilIdle()
        assertEquals(R.string.connect_error_sign_in_again, vm.message.value?.bodyRes)
        assertTrue(registered.isEmpty())
        coVerify(exactly = 0) { organizations.save(any(), any()) }
    }

    @Test
    fun `after a cancelled browser sign-in the pairing code still works`() = runTest(dispatcher) {
        val vm = viewModel()
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.signInWithBrowser()
        vm.authRequestConsumed()
        vm.cancelAuthorizing()
        assertEquals(ConnectStep.Confirm(site(), canPair = true), vm.step.value)

        vm.connectWithCode()
        advanceUntilIdle()

        coVerify(exactly = 1) { auth.redeemPairingCode(site(), CODE) }
        assertInstanceOf(ConnectStep.Connected::class.java, vm.step.value)
    }

    @Test
    fun `a link for another site replaces the running discovery and keeps its code to itself`() =
        runTest(dispatcher) {
            val first = CompletableDeferred<DiscoveryOutcome>()
            slow["first.example.org"] = first
            val second = CompletableDeferred<DiscoveryOutcome>()
            slow["studip.example.org"] = second
            val vm = viewModel()
            vm.start(ConnectRequest("first.example.org"))
            advanceUntilIdle()
            pending.offer(ConnectRequest("studip.example.org", code = CODE))
            advanceUntilIdle()

            first.complete(DiscoveryOutcome.Found(site().copy(id = "first.example.org"), null))
            advanceUntilIdle()
            assertEquals(ConnectStep.Discovering("studip.example.org"), vm.step.value)

            second.complete(DiscoveryOutcome.Found(site(), null))
            advanceUntilIdle()
            assertEquals(ConnectStep.Confirm(site(), canPair = true), vm.step.value)
        }

    @Test
    fun `going back stops the discovery`() = runTest(dispatcher) {
        val answer = CompletableDeferred<DiscoveryOutcome>()
        slow["studip.example.org"] = answer
        val vm = viewModel()
        vm.start(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        vm.back()
        answer.complete(DiscoveryOutcome.Found(site(), null))
        advanceUntilIdle()
        assertEquals(ConnectStep.Address(), vm.step.value)
    }

    @Test
    fun `the site of a running sign-in survives process death, the code does not`() = runTest(dispatcher) {
        val state = SavedStateHandle()
        val first = viewModel(savedState = state)
        pending.offer(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        first.signInWithBrowser()
        first.authRequestConsumed()
        assertFalse(state.keys().any { key -> state.get<Any>(key).toString().contains(CODE) })

        val restored = viewModel(savedState = state)
        assertEquals(site(), restored.authorizing.value)
        restored.onAuthResult(mockk())
        advanceUntilIdle()
        assertInstanceOf(ConnectStep.Connected::class.java, restored.step.value)
    }

    @Test
    fun `a suggested host prefills the address without connecting`() = runTest(dispatcher) {
        val vm = viewModel()
        pending.suggest(ConnectRequest("studip.example.org", code = CODE))
        advanceUntilIdle()
        assertEquals("studip.example.org", vm.address.value)
        assertEquals(ConnectStep.Address(), vm.step.value)
        assertTrue(asked.isEmpty())
    }

    private fun site(pairing: Boolean = true) = Organization(
        id = "studip.example.org",
        displayName = "Universität Musterstadt",
        shortTitle = "UMS",
        host = "studip.example.org",
        jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
        oauth2AuthorizeUrl = "https://studip.example.org/dispatch.php/api/oauth2/authorize",
        oauth2TokenUrl = "https://studip.example.org/jsonapi.php/v1/app-connect/token",
        oauth2ClientId = "7",
        oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
        iconUrl = null,
        webHomeUrl = "https://studip.example.org/",
        pairingAvailable = pairing,
    )

    private companion object {
        const val CODE = "7K2M9QX4T8WZ3RBN6FJ5HCDV0A"
    }
}
