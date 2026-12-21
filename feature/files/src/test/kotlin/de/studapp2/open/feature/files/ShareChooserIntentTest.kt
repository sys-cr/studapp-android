// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareChooserIntentTest {
    private val uri = Uri.parse("content://de.studapp2.open.fileprovider/files_open/f1/Skript.pdf")

    @Test
    fun wrapsOneSendOfTheFileInTheSystemChooser() {
        val chooser = shareChooserIntent(uri, "application/pdf", "Datei teilen")

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals("Datei teilen", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE))
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/pdf", send.type)
        assertEquals(uri, IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java))
    }

    @Test
    fun grantsReadAccessToTheFileOnly() {
        val chooser = shareChooserIntent(uri, "application/pdf", "Datei teilen")
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!

        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(0, send.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        assertEquals(1, send.clipData?.itemCount)
        assertEquals(uri, send.clipData?.getItemAt(0)?.uri)
    }
}
