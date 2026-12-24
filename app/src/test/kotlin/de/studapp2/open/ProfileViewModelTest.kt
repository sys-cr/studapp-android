// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.repository.UserRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

/** The profile card is cache first, as on iOS: stored profile at once, then the live one. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val users = mockk<UserRepository>()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the stored profile shows before the live read answers, then the live one replaces it`() =
        runTest(dispatcher) {
            val live = CompletableDeferred<UserProfile?>()
            coEvery { users.storedProfile(ORG) } returns STORED
            coEvery { users.fetchProfile(ORG, true) } coAnswers { live.await() }

            val vm = ProfileViewModel(ORG, users)
            runCurrent()

            assertEquals(STORED, vm.profile.value)
            assertTrue(vm.loading.value)

            live.complete(LIVE)
            advanceUntilIdle()

            assertEquals(LIVE, vm.profile.value)
            assertFalse(vm.loading.value)
        }

    @Test
    fun `offline the stored profile stays instead of an error`() = runTest(dispatcher) {
        coEvery { users.storedProfile(ORG) } returns STORED
        coEvery { users.fetchProfile(ORG, true) } returns null

        val vm = ProfileViewModel(ORG, users)
        advanceUntilIdle()

        assertEquals(STORED, vm.profile.value)
        assertFalse(vm.loading.value)
    }

    @Test
    fun `a throwing store or read still ends loading`() = runTest(dispatcher) {
        coEvery { users.storedProfile(ORG) } throws IOException("disk")
        coEvery { users.fetchProfile(ORG, true) } throws IOException("offline")

        val vm = ProfileViewModel(ORG, users)
        advanceUntilIdle()

        assertNull(vm.profile.value)
        assertFalse(vm.loading.value)
    }

    @Test
    fun `without a stored profile the live one is shown`() = runTest(dispatcher) {
        coEvery { users.storedProfile(ORG) } returns null
        coEvery { users.fetchProfile(ORG, true) } returns LIVE

        val vm = ProfileViewModel(ORG, users)
        advanceUntilIdle()

        assertEquals(LIVE, vm.profile.value)
    }

    @Test
    fun `a retry keeps what is shown and reads live again`() = runTest(dispatcher) {
        coEvery { users.storedProfile(ORG) } returns STORED
        coEvery { users.fetchProfile(ORG, true) } returns null
        val vm = ProfileViewModel(ORG, users)
        advanceUntilIdle()

        coEvery { users.fetchProfile(ORG, true) } returns LIVE
        vm.load()
        advanceUntilIdle()

        assertEquals(LIVE, vm.profile.value)
        coVerify(exactly = 1) { users.storedProfile(ORG) }
        coVerify(exactly = 2) { users.fetchProfile(ORG, true) }
    }

    @Test
    fun `returning reads again only while the server has not answered`() = runTest(dispatcher) {
        coEvery { users.storedProfile(ORG) } returns STORED
        coEvery { users.fetchProfile(ORG, true) } returns null
        val vm = ProfileViewModel(ORG, users)
        // The first read is still running.
        vm.loadIfMissing()
        advanceUntilIdle()
        coVerify(exactly = 1) { users.fetchProfile(ORG, true) }

        coEvery { users.fetchProfile(ORG, true) } returns LIVE
        vm.loadIfMissing()
        advanceUntilIdle()
        assertEquals(LIVE, vm.profile.value)

        vm.loadIfMissing()
        advanceUntilIdle()
        coVerify(exactly = 2) { users.fetchProfile(ORG, true) }
    }

    private companion object {
        const val ORG = "org"
        val STORED = UserProfile("u1", "dev", "Dev Student", "Dev", "Student", null, null, setOf("autor"), ORG)
        val LIVE = STORED.copy(email = "dev@example.org", roles = setOf("tutor"))
    }
}
