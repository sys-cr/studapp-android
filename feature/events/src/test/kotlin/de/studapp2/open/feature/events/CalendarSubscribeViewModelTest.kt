// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import de.studapp2.open.core.domain.IcalKeyAnswer
import de.studapp2.open.core.domain.IcalSubscription
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.IcalKeyRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * The one-action way into a calendar subscription: what the sheet shows, what
 * the app keeps, and what happens when the route does not answer.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarSubscribeViewModelTest {

    private val prefs = mockk<AppPreferences>(relaxed = true)
    private val keys = mockk<IcalKeyRepository>(relaxed = true)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = CalendarSubscribeViewModel(
        orgId = ORG,
        jsonApiBaseUrl = BASE,
        prefs = prefs,
        keys = keys,
    )

    @Test
    fun `a site that hands the key out gets the one-action sheet`() = runTest {
        coEvery { keys.isAvailable() } returns true

        val vm = viewModel()
        advanceUntilIdle()

        assertTrue(vm.state.value.automatic)
    }

    @Test
    fun `a site without the route leaves the manual way`() = runTest {
        coEvery { keys.isAvailable() } returns false

        val vm = viewModel()
        advanceUntilIdle()

        assertFalse(vm.state.value.automatic)
    }

    @Test
    fun `the subscription takes the address the site built and keeps the key`() = runTest {
        coEvery { keys.subscription() } returns keyAnswer("XtlMLwYW", "webcal://studip.example.org/feed")
        val vm = viewModel()

        assertEquals("webcal://studip.example.org/feed", vm.subscriptionFromStudIp())

        coVerify { prefs.setIcalKey(ORG, "XtlMLwYW") }
        assertNull(vm.state.value.failure)
        assertFalse(vm.state.value.working)
    }

    @Test
    fun `without an address from the site the app builds one from its key`() = runTest {
        coEvery { keys.subscription() } returns keyAnswer("XtlMLwYW", null)
        val vm = viewModel()

        assertEquals(
            "webcal://studip.example.org/dispatch.php/ical/index/XtlMLwYW",
            vm.subscriptionFromStudIp(),
        )
    }

    @Test
    fun `an address on another host is dropped for the app's own`() = runTest {
        coEvery { keys.subscription() } returns keyAnswer("XtlMLwYW", "webcal://evil.example/feed")
        val vm = viewModel()

        assertEquals(
            "webcal://studip.example.org/dispatch.php/ical/index/XtlMLwYW",
            vm.subscriptionFromStudIp(),
            "the key may only go to the site the app is signed in to",
        )
    }

    @Test
    fun `an address on another port of the site is dropped for the app's own`() = runTest {
        coEvery { keys.subscription() } returns
            keyAnswer("XtlMLwYW", "webcal://studip.example.org:8443/feed")
        val vm = viewModel()

        assertEquals(
            "webcal://studip.example.org/dispatch.php/ical/index/XtlMLwYW",
            vm.subscriptionFromStudIp(),
            "calendar apps reach the site on port 443 only",
        )
    }

    @Test
    fun `an address with the default port spelled out or an upper-case host is kept`() = runTest {
        for (url in listOf("webcal://studip.example.org:443/feed", "webcal://STUDIP.example.org/feed")) {
            coEvery { keys.subscription() } returns keyAnswer("XtlMLwYW", url)
            assertEquals(url, viewModel().subscriptionFromStudIp())
        }
    }

    @Test
    fun `a key from the plugin builds the address when the site gave none`() = runTest {
        val key = "k3v9q0x7m2c8w1z5r6t4y8u0i2o3p9a1" // gitleaks:allow (made-up test key)
        coEvery { keys.subscription() } returns keyAnswer(key, null)

        assertEquals(
            "webcal://studip.example.org/dispatch.php/ical/index/$key",
            viewModel().subscriptionFromStudIp(),
        )
    }

    @Test
    fun `a site at its key limit says so and keeps no key`() = runTest {
        coEvery { keys.subscription() } returns IcalKeyAnswer.TooManyNewKeys
        val vm = viewModel()

        assertNull(vm.subscriptionFromStudIp())

        assertEquals(CalendarSubscribeViewModel.Failure.TOO_MANY_NEW_KEYS, vm.state.value.failure)
        assertFalse(vm.state.value.working)
        coVerify(exactly = 0) { prefs.setIcalKey(any(), any()) }
    }

    @Test
    fun `a route that does not answer says so and keeps no key`() = runTest {
        coEvery { keys.subscription() } returns IcalKeyAnswer.Unavailable
        val vm = viewModel()

        assertNull(vm.subscriptionFromStudIp())

        assertEquals(CalendarSubscribeViewModel.Failure.FETCH, vm.state.value.failure)
        coVerify(exactly = 0) { prefs.setIcalKey(any(), any()) }
    }

    @Test
    fun `a route switched off after the discovery leads to the manual way`() = runTest {
        coEvery { keys.isAvailable() } returns true
        coEvery { keys.subscription() } returns IcalKeyAnswer.SwitchedOff
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.state.value.automatic)

        assertNull(vm.subscriptionFromStudIp())

        assertFalse(vm.state.value.automatic)
        assertTrue(vm.state.value.switchedOff)
        assertNull(vm.state.value.failure, "a hint, not an error")
        assertFalse(vm.state.value.working)
        coVerify(exactly = 0) { prefs.setIcalKey(any(), any()) }
    }

    @Test
    fun `the reset drops the key here as well`() = runTest {
        coEvery { keys.reset() } returns true
        val vm = viewModel()

        vm.resetKey()

        coVerify { prefs.setIcalKey(ORG, "") }
        assertNull(vm.state.value.failure)
        assertTrue(vm.state.value.resetDone)
    }

    @Test
    fun `a key that makes no address says so and is not kept`() = runTest {
        coEvery { keys.subscription() } returns keyAnswer("a-b", null)
        val vm = viewModel()

        assertNull(vm.subscriptionFromStudIp())

        assertEquals(CalendarSubscribeViewModel.Failure.FETCH, vm.state.value.failure)
        coVerify(exactly = 0) { prefs.setIcalKey(any(), any()) }
    }

    @Test
    fun `a key that cannot be stored still subscribes`() = runTest {
        coEvery { keys.subscription() } returns keyAnswer("XtlMLwYW", null)
        coEvery { prefs.setIcalKey(any(), any()) } throws java.io.IOException("disk full")

        assertEquals(
            "webcal://studip.example.org/dispatch.php/ical/index/XtlMLwYW",
            viewModel().subscriptionFromStudIp(),
        )
    }

    @Test
    fun `a reset the site refused keeps the key and says so`() = runTest {
        coEvery { keys.reset() } returns false
        val vm = viewModel()

        vm.resetKey()

        assertEquals(CalendarSubscribeViewModel.Failure.RESET, vm.state.value.failure)
        coVerify(exactly = 0) { prefs.setIcalKey(any(), any()) }
    }

    private fun keyAnswer(key: String, subscribeUrl: String?) =
        IcalKeyAnswer.Key(IcalSubscription(key, subscribeUrl))

    private companion object {
        const val ORG = "studip.example.org"
        const val BASE = "https://studip.example.org/jsonapi.php/v1/"
    }
}
