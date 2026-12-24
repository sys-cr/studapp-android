// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import de.studapp2.open.core.domain.SessionState
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The system file browser learns about a sign-in and a sign-out. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class DocumentRootsTest {

    @Test
    fun `signing in and out announces new roots, a token refresh does not`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        var notified = 0
        context.contentResolver.registerContentObserver(
            DocumentsContract.buildRootsUri(documentsAuthority(context)),
            false,
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    notified++
                }
            },
        )
        val session = MutableStateFlow<SessionState?>(null)
        val job = launch(Dispatchers.Unconfined) { followDocumentRoots(context, session) }
        assertEquals(0, notified)

        session.value = signedIn()
        assertEquals(1, notified)
        session.value = signedIn()
        assertEquals(1, notified)
        session.value = null
        assertEquals(2, notified)
        job.cancel()
    }

    private fun signedIn() = mockk<SessionState> { every { orgId } returns "org" }
}
