// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.app.Application
import android.content.ComponentName
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import de.studapp2.open.core.domain.ScheduleSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What needs the platform: finding a calendar app, and drawing the timetable. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class)
class ScheduleOnDeviceTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val feed = "webcal://studip.example.org/dispatch.php/ical/index/Ab3xY9p2"

    @Test
    fun `without an app for the feed no empty chooser opens`() {
        assertFalse(openWebcalSubscription(app, feed))

        val calendar = ComponentName("org.example.calendar", "org.example.calendar.Subscribe")
        shadowOf(app.packageManager).addActivityIfNotPresent(calendar)
        shadowOf(app.packageManager).addIntentFilterForActivity(
            calendar,
            IntentFilter("android.intent.action.VIEW").apply {
                addCategory("android.intent.category.DEFAULT")
                addDataScheme("webcal")
            },
        )
        assertTrue(openWebcalSubscription(app, feed))
    }

    @Test
    fun `the printed timetable takes the tones of the screen`() {
        val page = Bitmap.createBitmap(842, 595, Bitmap.Config.ARGB_8888)
        val slots = listOf(
            slot("a", "Algorithmen und Datenstrukturen mit Übung", 10 * 60),
            slot("b", "Lineare Algebra", 10 * 60),
        )
        val tones = mapOf("a" to 0xFF112233.toInt(), "b" to 0xFFFFEE88.toInt())

        drawSchedule(
            Canvas(page),
            "Stundenplan",
            slots,
            ScheduleLabels(
                weekdays = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So"),
                printFailed = "",
                toneOf = { tones.getValue(it.id) },
                timeOf = { "10:00–12:00" },
            ),
        )

        val pixels = IntArray(842 * 595).also { page.getPixels(it, 0, 842, 0, 0, 842, 595) }.toSet()
        assertEquals(tones.values.toSet(), tones.values.filter { it in pixels }.toSet())
    }

    private fun slot(id: String, title: String, start: Int) = ScheduleSlot(
        id = id,
        orgId = "org",
        title = title,
        weekday = 1,
        startMinutes = start,
        endMinutes = start + 120,
        location = "Raum 101",
    )
}
