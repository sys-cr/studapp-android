// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.data.auth.AuthService
import de.studapp2.open.data.auth.EndedSession
import de.studapp2.open.data.persistence.AppDatabase
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** The tokens go first, then the site hears of the sign-out, and its silence stops nothing. */
class SessionTeardownRevocationTest {

    private val events = CopyOnWriteArrayList<String>()
    private val ended = mockk<EndedSession>()
    private val auth = mockk<AuthService>(relaxed = true) {
        coEvery { clearAllSessions(any()) } answers {
            events += "clear:${firstArg<String?>()}"
            listOf(ended)
        }
    }

    private fun teardown() = SessionTeardown(
        database = mockk<AppDatabase>(relaxed = true),
        authService = auth,
        clearAccountPreferences = {},
        deviceSurfaces = DeviceSurfaces(refreshHomeWidgets = {}, clearReminders = {}),
        cacheRoot = File(System.getProperty("java.io.tmpdir"), "teardown-revocation-test"),
        memoryCaches = mockk(relaxed = true),
        sessionRepository = mockk(relaxed = true),
        logWarning = {},
    )

    @Test
    fun `the refresh token is deleted before it is revoked`() = runTest {
        coEvery { auth.revoke(ended) } answers {
            events += "revoke"
            true
        }

        assertTrue(teardown().run(orgId = ORG).isEmpty())

        assertEquals(listOf("clear:$ORG", "revoke"), events.toList())
    }

    @Test
    fun `a failed revocation fails no step`() = runTest {
        coEvery { auth.revoke(ended) } returns false

        assertTrue(teardown().run(orgId = ORG).isEmpty())
    }

    private companion object {
        const val ORG = "studip.example.org"
    }
}
