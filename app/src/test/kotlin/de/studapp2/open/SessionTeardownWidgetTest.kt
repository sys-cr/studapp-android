// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.data.auth.AuthService
import de.studapp2.open.data.persistence.AppDatabase
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The home-screen widget reads Room and the session live, so a wipe empties its
 * source – but it keeps its last rendering until something asks it to draw
 * again, which otherwise happens on Glance's own schedule. Until then the next
 * appointment of the account that just signed out stays readable on the home
 * screen.
 */
class SessionTeardownWidgetTest {

    private var widgetRefreshes = 0
    private var reminderClears = 0
    private val clearReminders: suspend () -> Unit = { reminderClears++ }

    private fun teardown(
        refresh: suspend () -> Unit = { widgetRefreshes++ },
        sessionRepository: SessionStateRepository = mockk(relaxed = true),
    ) = SessionTeardown(
        database = mockk<AppDatabase>(relaxed = true),
        authService = mockk<AuthService>(relaxed = true),
        clearAccountPreferences = {},
        deviceSurfaces = DeviceSurfaces(refreshHomeWidgets = refresh, clearReminders = clearReminders),
        cacheRoot = File(System.getProperty("java.io.tmpdir"), "teardown-test"),
        memoryCaches = mockk(relaxed = true),
        sessionRepository = sessionRepository,
        logWarning = {},
    )

    @Test
    fun `signing out asks the home widget to draw itself again`() = runTest {
        val failed = teardown().run(orgId = "campus")

        assertEquals(1, widgetRefreshes)
        assertTrue("no step may fail on a clean wipe: $failed", failed.isEmpty())
    }

    @Test
    fun `signing out withdraws the reminders before sessions`() = runTest {
        teardown().run(orgId = "campus")

        assertEquals(1, reminderClears)
    }

    @Test
    fun `a widget that cannot be refreshed is reported but does not stop the wipe`() = runTest {
        var sessionCleared = false
        val failed = teardown(
            refresh = { error("no widget host") },
            sessionRepository = object : SessionStateRepository by mockk(relaxed = true) {
                override suspend fun clear() {
                    sessionCleared = true
                }
            },
        ).run(orgId = "campus")

        assertEquals(listOf(SessionTeardown.STEP_WIDGETS), failed)
        assertTrue("the session row must still be dropped", sessionCleared)
    }
}
