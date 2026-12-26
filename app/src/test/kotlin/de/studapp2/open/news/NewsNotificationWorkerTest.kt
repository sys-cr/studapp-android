// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import de.studapp2.open.core.domain.Activity
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.data.jsonapi.ActivityStreamClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

class NewsNotificationWorkerTest {
    private val prefs = mockk<AppPreferences>(relaxed = true) {
        every { backgroundSyncEnabled } returns flowOf(true)
        every { notificationsEnabled } returns flowOf(true)
        every { lastActivityPoll } returns flowOf(LAST_POLL)
        every { pendingEnrolments(any()) } returns flowOf(emptyList())
    }
    private val sessions = mockk<SessionStateRepository> {
        coEvery { currentSession() } returns SessionState(
            orgId = "studip.example.org",
            loggedInAt = 1L,
            lastForegroundAt = 1L,
            jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
            orgDisplayName = "Universität Musterstadt",
        )
    }
    private val stream = mockk<ActivityStreamClient> {
        coEvery { serverNow() } returns SERVER_NOW
    }

    @BeforeEach
    fun setUp() {
        startKoin {
            modules(
                module {
                    single { prefs }
                    single { sessions }
                    single { mockk<HiddenAuthorRepository>(relaxed = true) }
                    factory { mockk<CourseRepository>(relaxed = true) }
                    factory { stream }
                },
            )
        }
    }

    @AfterEach
    fun tearDown() = stopKoin()

    @Test
    fun `without an answer the next poll asks for the same span again`() = runTest {
        run(answer = null)
        coVerify(exactly = 1) { stream.newSince(LAST_POLL, SERVER_NOW, any()) }
        coVerify(exactly = 0) { prefs.setLastActivityPoll(any()) }
    }

    @Test
    fun `an answer without news moves the span on`() = runTest {
        run(answer = emptyList())
        coVerify(exactly = 1) { prefs.setLastActivityPoll(SERVER_NOW) }
    }

    private suspend fun run(answer: List<Activity>?) {
        coEvery { stream.newSince(any(), any(), any()) } returns answer
        NewsNotificationWorker(mockk(relaxed = true), mockk(relaxed = true)).doWork()
    }

    private companion object {
        const val LAST_POLL = 1_750_000_000L
        const val SERVER_NOW = 1_750_003_600L
    }
}
