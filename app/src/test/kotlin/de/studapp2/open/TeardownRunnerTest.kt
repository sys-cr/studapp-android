// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * "Delete all data" ran in the settings screen's composition
 * scope – leaving settings cancelled the wipe half-way – and nobody was told
 * which steps failed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TeardownRunnerTest {
    private val teardown = mockk<SessionTeardown>()

    @Test
    fun `leaving the screen that asked for the wipe does not stop it`() = runTest {
        val release = CompletableDeferred<Unit>()
        coEvery { teardown.run("org", any()) } coAnswers {
            release.await()
            emptyList()
        }
        val runner = TeardownRunner(teardown, this)
        val screen = TestScope(testScheduler)

        screen.launch { runner.start("org", TeardownReason.EraseAll) }
        advanceUntilIdle()
        screen.cancel() // the user leaves settings while the wipe runs
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(TeardownOutcome(TeardownReason.EraseAll, emptyList()), runner.outcome.value)
    }

    @Test
    fun `failed steps reach the user instead of being swallowed`() = runTest {
        coEvery { teardown.run(any(), any()) } returns listOf("search-index")
        val runner = TeardownRunner(teardown, this)

        runner.start("org", TeardownReason.SignOut).await()

        assertEquals(listOf("search-index"), runner.outcome.value?.failedSteps)
        runner.acknowledge()
        assertNull(runner.outcome.value)
    }

    @Test
    fun `a second request while a wipe runs joins it`() = runTest {
        val release = CompletableDeferred<Unit>()
        coEvery { teardown.run(any(), any()) } coAnswers {
            release.await()
            emptyList()
        }
        val runner = TeardownRunner(teardown, this)

        val first = runner.start("org", TeardownReason.EraseAll)
        val second = runner.start("org", TeardownReason.SignOut)
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(first, second)
        coVerify(exactly = 1) { teardown.run(any(), any()) }
    }

    @Test
    fun `one ended session is told by its most specific reason`() = runTest {
        val release = CompletableDeferred<Unit>()
        coEvery { teardown.run(any(), any()) } coAnswers {
            release.await()
            emptyList()
        }
        val runner = TeardownRunner(teardown, this)

        runner.start("org", TeardownReason.SignOut)
        runner.start("org", TeardownReason.AccessBlocked)
        runner.start("org", TeardownReason.DeviceRemoved)
        runner.start("other", TeardownReason.AccessPrivileged)
        release.complete(Unit)
        advanceUntilIdle()

        assertEquals(TeardownOutcome(TeardownReason.AccessBlocked, emptyList(), "org"), runner.outcome.value)
        coVerify(exactly = 1) { teardown.run("org", false) }
    }

    @Test
    fun `deleting all data during a sign-out still erases what the sign-out keeps`() = runTest {
        val release = CompletableDeferred<Unit>()
        coEvery { teardown.run(any(), any()) } coAnswers {
            release.await()
            emptyList()
        }
        val runner = TeardownRunner(teardown, this)

        runner.start("org", TeardownReason.SignOut)
        val erase = runner.start("org", TeardownReason.EraseAll)
        assertEquals(erase, runner.start("org", TeardownReason.SignOut))
        release.complete(Unit)
        advanceUntilIdle()

        coVerifyOrder {
            teardown.run("org", false)
            teardown.run("org", true)
        }
        assertEquals(TeardownReason.EraseAll, runner.outcome.value?.reason)
    }
}
