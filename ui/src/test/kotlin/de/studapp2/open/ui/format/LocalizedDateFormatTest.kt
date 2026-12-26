// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.format

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/** Times follow the clock set on the device, not the habit of the language. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class LocalizedDateFormatTest {

    private val afternoon = LocalDateTime.of(2026, 9, 16, 14, 15).atZone(ZoneId.systemDefault()).toEpochSecond()

    private fun text(style: LocalizedDateFormat.Style, locale: Locale, is24Hour: Boolean) =
        LocalizedDateFormat.of(style, locale, is24Hour).formatEpochSeconds(afternoon).replace('\u202F', ' ')

    @Test
    fun `a time follows the clock of the device`() {
        val style = LocalizedDateFormat.Style.TIME
        assertEquals("14:15", text(style, Locale.US, is24Hour = true))
        assertEquals("2:15 PM", text(style, Locale.US, is24Hour = false))
        assertEquals("14:15", text(style, Locale.GERMANY, is24Hour = true))
        assertEquals("2:15 PM", text(style, Locale.GERMANY, is24Hour = false))
    }

    @Test
    fun `a date with a time follows it too`() {
        val style = LocalizedDateFormat.Style.FULL_DATE_TIME
        assertEquals("Wednesday, September 16, 2026 at 14:15", text(style, Locale.US, is24Hour = true))
        assertEquals("Mittwoch, 16. September 2026 um 14:15", text(style, Locale.GERMANY, is24Hour = true))
    }
}
