// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import android.content.ClipDescription
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Copying a chat message must not put it into the system's paste preview:
 * whoever is looking at the screen is not the person who copied it.
 */
@RunWith(RobolectricTestRunner::class)
// The app's minimum: the marking has to hold from the oldest version it runs on.
// Without this, Robolectric falls back to API 23, where the field does not exist.
@Config(sdk = [33])
class BlubberClipboardTest {

    @Test
    fun `copied chat text is marked as sensitive`() {
        val clip = sensitivePlainText("Treffen um 18 Uhr im Raum 1502")

        val extras = requireNotNull(clip.description.extras) { "the clip carries no description extras" }
        assertTrue(extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
        assertEquals("Treffen um 18 Uhr im Raum 1502", clip.getItemAt(0).text)
    }

    @Test
    fun `the clip carries no label that would name the app or the channel`() {
        assertEquals(null, sensitivePlainText("x").description.label)
    }
}
