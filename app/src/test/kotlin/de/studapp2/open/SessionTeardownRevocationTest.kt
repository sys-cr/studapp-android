// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.data.auth.AuthService
import de.studapp2.open.data.persistence.AppDatabase
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** The site hears of the sign-out before the tokens go, and its silence stops nothing. */
class SessionTeardownRevocationTest {

    private val events = CopyOnWriteArrayList<String>()
    private val auth = mockk<AuthService>(relaxed = true) {
        coEvery { clearSession(any()) } answers { events += "clear" }
    }

    private fun teardown(revoke: suspend (String) -> Unit) = SessionTeardown(
        database = mockk<AppDatabase>(relaxed = true),
        authService = auth,
        clearAccountPreferences = {},
        deviceSurfaces = DeviceSurfaces(refreshHomeWidgets = {}, clearReminders = {}),
        cacheRoot = File(System.getProperty("java.io.tmpdir"), "teardown-revocation-test"),
        memoryCaches = mockk(relaxed = true),
        sessionRepository = mockk(relaxed = true),
        revokeTokens = revoke,
        logWarning = {},
    )

    @Test
    fun `the refresh token is revoked before it is deleted`() = runTest {
        val failed = teardown { orgId -> events += "revoke:$orgId" }.run(orgId = ORG)

        assertTrue(failed.isEmpty())
        assertEquals(listOf("revoke:$ORG", "clear"), events.toList())
    }

    @Test
    fun `a failed revocation still deletes the tokens and fails no step`() = runTest {
        val failed = teardown { throw IOException("offline") }.run(orgId = ORG)

        assertTrue("revocation is best effort: $failed", failed.isEmpty())
        assertEquals(listOf("clear"), events.toList())
    }

    private companion object {
        const val ORG = "studip.example.org"
    }
}
