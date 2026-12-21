// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.widget

import de.studapp2.open.data.persistence.entity.EventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which appointment the home-screen widget shows, and what it keeps when reading fails. */
class NextEventWidgetTest {

    @Test
    fun `an event that has ended is not shown`() {
        val events = listOf(event("over", start = NOW - 7_200, end = NOW - 1), event("next", start = NOW + 600))

        assertEquals("next", nextWidgetEvent(events, NOW)?.id)
    }

    @Test
    fun `a running event is still the next one`() {
        val events = listOf(event("running", start = NOW - 600, end = NOW + 600), event("later", start = NOW + 3_600))

        assertEquals("running", nextWidgetEvent(events, NOW)?.id)
    }

    @Test
    fun `a cancelled event is skipped and nothing left means nothing shown`() {
        assertNull(nextWidgetEvent(listOf(event("cancelled", start = NOW + 60, cancelled = true)), NOW))
        assertNull(nextWidgetEvent(emptyList(), NOW))
    }

    @Test
    fun `a failed read keeps the state shown last instead of the empty one`() {
        val shown = NextEventWidget.WidgetState("Logik", "Mo., 3. Nov., 10:00")

        assertEquals(shown, NextEventWidget.shownState(shown))
        assertEquals(shown, NextEventWidget.shownState(null))
        // Nothing to show (signed out, no events) is a successful read and replaces it.
        assertEquals(NextEventWidget.WidgetState.EMPTY, NextEventWidget.shownState(NextEventWidget.WidgetState.EMPTY))
        assertEquals(NextEventWidget.WidgetState.EMPTY, NextEventWidget.shownState(null))
    }

    private fun event(id: String, start: Long, end: Long = start + 5_400, cancelled: Boolean = false) = EventEntity(
        id = id,
        title = id,
        description = null,
        start = start,
        end = end,
        location = null,
        courseId = null,
        eventType = null,
        orgId = "org",
        isCancelled = cancelled,
    )

    private companion object {
        const val NOW = 1_762_000_000L
    }
}
