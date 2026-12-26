// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

import android.app.Application
import android.os.CancellationSignal
import android.os.OperationCanceledException
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Files app can give up on a document it is opening. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OpenDocumentCancellationTest {
    @Test
    fun `the file is handed over when nobody cancels`() {
        assertEquals("f1", runUntilCancelled(CancellationSignal()) { "f1" })
        assertEquals("f1", runUntilCancelled(null) { "f1" })
    }

    @Test
    fun `cancelling ends the download`() {
        val signal = CancellationSignal()

        assertThrows(OperationCanceledException::class.java) {
            runUntilCancelled(signal) {
                signal.cancel()
                awaitCancellation()
            }
        }
    }
}
