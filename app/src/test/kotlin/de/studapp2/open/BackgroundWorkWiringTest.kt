// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.di.appModule
import de.studapp2.open.news.NewsSyncScheduler
import de.studapp2.open.storage.FakeAndroidKeyStore
import de.studapp2.open.storage.ProductionSources
import de.studapp2.open.storage.initWorkManager
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * The background work at the composition root: the news poll is enqueued for
 * a session, stopped by the sign-out the app wires in Koin (one already underway
 * would post the old account's news after the wipe), and back for the next
 * session. Plus a source guard that no worker class exists without being
 * scheduled – a worker nobody enqueues is dead code that looks like a feature.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackgroundWorkWiringTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private lateinit var koin: Koin

    @Before
    fun setUp() {
        FakeAndroidKeyStore.install()
        initWorkManager(context)
        koin = startKoin {
            allowOverride(true)
            androidContext(context)
            modules(appModule)
        }.koin
    }

    @After
    fun tearDown() {
        koin.get<AppDatabase>().close()
        stopKoin()
    }

    @Test
    fun `the news poll runs per session and stops at sign-out`() = runBlocking {
        NewsSyncScheduler.schedule(context)
        val scheduled = poll()
        assertEquals(WorkInfo.State.ENQUEUED, scheduled.state)
        assertTrue("the poll must repeat", scheduled.periodicityInfo != null)
        assertEquals(NetworkType.CONNECTED, scheduled.constraints.requiredNetworkType)

        koin.get<SessionTeardown>().run("org")
        assertEquals("sign-out left the poll running", WorkInfo.State.CANCELLED, poll().state)

        // The next session schedules again (KEEP must not hold on to the cancelled one).
        NewsSyncScheduler.schedule(context)
        assertEquals(WorkInfo.State.ENQUEUED, poll().state)
    }

    @Test
    fun `the poll runs at the interval the site asks for`() {
        NewsSyncScheduler.schedule(context)
        assertEquals(TimeUnit.MINUTES.toMillis(30), poll().periodicityInfo!!.repeatIntervalMillis)

        NewsSyncScheduler.schedule(context, intervalMinutes = 45)
        assertEquals(TimeUnit.MINUTES.toMillis(45), poll().periodicityInfo!!.repeatIntervalMillis)

        // The app start without a site leaves the session's interval alone.
        NewsSyncScheduler.schedule(context)
        assertEquals(TimeUnit.MINUTES.toMillis(45), poll().periodicityInfo!!.repeatIntervalMillis)

        // Below WorkManager's floor of 15 minutes is not possible.
        NewsSyncScheduler.schedule(context, intervalMinutes = 5)
        assertEquals(TimeUnit.MINUTES.toMillis(15), poll().periodicityInfo!!.repeatIntervalMillis)
    }

    @Test
    fun `every session start schedules the poll`() {
        // Sign-out cancels the poll and the process lives on, so the app start
        // alone would leave the next session without one.
        val sources = ProductionSources.kotlinFiles()
        val bootstrap = sources.entries.single { it.key.endsWith("/MainShell.kt") }.value
            .substringAfter("private fun BootstrapSync(")
            .substringBefore("\n}\n")

        assertTrue("BootstrapSync no longer schedules the news poll", "NewsSyncScheduler.schedule(" in bootstrap)
    }

    @Test
    fun `every worker class is scheduled somewhere`() {
        val sources = ProductionSources.kotlinFiles()
        val workers = sources.values.flatMap { text -> WORKER_CLASS.findAll(text).map { it.groupValues[1] } }
        assertTrue("the scan finds no worker at all", workers.isNotEmpty())

        val unscheduled = workers.filterNot { worker ->
            val request = Regex(
                """(OneTime|Periodic)WorkRequestBuilder<$worker>|WorkRequest\.Builder\($worker::class""",
            )
            sources.values.any { request.containsMatchIn(it) }
        }

        assertEquals("worker classes nothing enqueues", emptyList<String>(), unscheduled)
    }

    private fun poll(): WorkInfo {
        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(NewsSyncScheduler.WORK_NAME).get()
        val latest = infos.lastOrNull()
        assertNotNull("the news poll is not enqueued", latest)
        return latest!!
    }

    private companion object {
        /** `class X(…) : CoroutineWorker(…)` and the other WorkManager base classes. */
        val WORKER_CLASS = Regex(
            """class\s+(\w+)\s*\([^)]*\)\s*:\s*(CoroutineWorker|Worker|ListenableWorker|RxWorker)\(""",
        )
    }
}
