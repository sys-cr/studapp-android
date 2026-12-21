// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.data.jsonapi.holdingProblemNotices
import de.studapp2.open.data.persistence.AppDatabase
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Sign-out wiped Room while a sync was still underway; pages that arrived after
 * the wipe were written back, and the next person signing in to the same
 * organisation saw them. The teardown has to stop the producers first.
 *
 * Room is modelled by [rows]: a sync writes to it, the database step clears it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionTeardownProducersTest {

    private val rows = CopyOnWriteArrayList<String>()
    private val events = CopyOnWriteArrayList<String>()
    private val work = SessionWork(cancelBackgroundWork = { events += "stop-background" })
    private val wiped = CountDownLatch(1)

    private fun teardown() = SessionTeardown(
        database = mockk<AppDatabase>(relaxed = true) {
            every { clearAllTables() } answers {
                events += "wipe"
                rows.clear()
                wiped.countDown()
            }
        },
        authService = mockk(relaxed = true),
        clearAccountPreferences = {},
        deviceSurfaces = DeviceSurfaces(refreshHomeWidgets = {}, clearReminders = {}),
        cacheRoot = File(System.getProperty("java.io.tmpdir"), "teardown-producers-test"),
        memoryCaches = mockk(relaxed = true),
        sessionRepository = mockk(relaxed = true),
        sessionWork = work,
        logWarning = {},
    )

    @Test
    fun `a sync page arriving after sign-out is not written back`() = runTest {
        val requestSent = CompletableDeferred<Unit>()
        val page = CompletableDeferred<String>()
        val sync = launch {
            // What the JSON:API client's token lookup does for every request.
            work.enlistCurrent()
            requestSent.complete(Unit)
            rows += page.await()
        }
        requestSent.await()

        val failed = teardown().run(orgId = ORG)
        page.complete("course of the previous account")
        sync.join()

        assertTrue("no step may fail on a clean wipe: $failed", failed.isEmpty())
        assertEquals(emptyList<String>(), rows.toList())
    }

    @Test
    fun `work whose request ran in a problem scope is stopped as well`() = runTest {
        val fetched = CompletableDeferred<Unit>()
        val sync = launch {
            val page = holdingProblemNotices {
                work.enlistCurrent()
                "course of the previous account"
            }
            // The request is through; the coroutine that stores its answer is another job.
            fetched.complete(Unit)
            CompletableDeferred<Unit>().await()
            rows += page
        }
        fetched.await()

        assertTrue(teardown().run(orgId = ORG).isEmpty())

        assertTrue(sync.isCancelled)
        assertEquals(emptyList<String>(), rows.toList())
    }

    @Test
    fun `a write already running finishes before the wipe, not after it`() = runTest {
        val writeStarted = CompletableDeferred<Unit>()
        val commit = CompletableDeferred<Unit>()
        launch {
            work.enlistCurrent()
            // A Room transaction that has begun runs to its end despite cancellation.
            withContext(NonCancellable) {
                writeStarted.complete(Unit)
                commit.await()
                rows += "course of the previous account"
                events += "write"
            }
        }
        writeStarted.await()

        val teardownRun = async { teardown().run(orgId = ORG) }
        runCurrent()
        // The wipe hops to Dispatchers.IO, outside virtual time: give a wipe that
        // does not wait real time to happen before the write is let through.
        // Blocking, not suspending, so virtual time (and the join timeout) stands still.
        wiped.await(WIPE_GRACE_MS, TimeUnit.MILLISECONDS)
        // The barrier is released even on failure, or the write never ends.
        try {
            assertFalse("the wipe must wait for the running write", teardownRun.isCompleted)
        } finally {
            commit.complete(Unit)
        }

        assertTrue(teardownRun.await().isEmpty())
        assertEquals(listOf("stop-background", "write", "wipe"), events.toList())
        assertEquals(emptyList<String>(), rows.toList())
    }

    @Test
    fun `background work is stopped before anything is wiped`() = runTest {
        teardown().run(orgId = ORG)

        assertEquals(listOf("stop-background", "wipe"), events.toList())
    }

    @Test
    fun `a request starting during sign-out is refused, and the next session may sync again`() = runTest {
        val commit = CompletableDeferred<Unit>()
        launch {
            work.enlistCurrent()
            withContext(NonCancellable) { commit.await() }
        }
        runCurrent()
        val teardownRun = async { teardown().run(orgId = ORG) }
        runCurrent()

        // Teardown is waiting for the running write; a newcomer must not start.
        val latecomer = launch {
            work.enlistCurrent()
            rows += "late page"
        }
        runCurrent()
        try {
            assertTrue(latecomer.isCancelled)
        } finally {
            commit.complete(Unit)
        }
        teardownRun.await()

        val nextSession = launch {
            work.enlistCurrent()
            rows += "next account"
        }
        nextSession.join()
        assertEquals(listOf("next account"), rows.toList())
    }

    private companion object {
        const val ORG = "campus"
        const val WIPE_GRACE_MS = 300L
    }
}
