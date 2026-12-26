// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import de.studapp2.open.core.domain.SessionState
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * A damaged session file starts the app signed out, one that cannot be read at
 * the moment is left as it is. The store is one per process and reads its file
 * once, so one test walks through both.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSessionRepositoryTest {

    private val files = Files.createTempDirectory("session").toFile()
    private val context = mockk<Context>().also { context ->
        every { context.filesDir } returns files
        every { context.applicationContext } returns context
    }
    private val sessionFile = File(files, "datastore/studapp_session.preferences_pb")
    private val repository = DataStoreSessionRepository(context)

    @Test
    fun `an unreadable file is waited for, a damaged one ends the session`() = runTest {
        // A link to a directory: the file is there, but reading it fails.
        assertTrue(sessionFile.parentFile.mkdirs())
        Files.createSymbolicLink(sessionFile.toPath(), files.toPath())
        assertTrue(runCatching { repository.currentSession() }.exceptionOrNull() is IOException)
        val observed = async { repository.observeSession().first() }
        advanceTimeBy(500)
        assertFalse(observed.isCompleted)

        val damaged = File(files, "damaged").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        Files.move(damaged.toPath(), sessionFile.toPath(), StandardCopyOption.ATOMIC_MOVE)

        assertNull(observed.await())
        assertNull(repository.currentSession())
        assertTrue(repository.wasDamaged())

        repository.save(SESSION)
        assertEquals(SESSION, repository.currentSession())
        assertFalse(repository.wasDamaged())
    }

    private companion object {
        val SESSION = SessionState(
            orgId = "studip.example.org",
            subClaim = null,
            loggedInAt = 1L,
            lastForegroundAt = 1L,
            jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
            orgDisplayName = "Universität Musterstadt",
        )
    }
}
