// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import de.studapp2.open.core.domain.ScheduleSlot
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Weekend slots, early/late slots and overlaps in the weekly timetable. */
class TimetableLayoutTest {

    @Test
    fun `an ordinary week keeps the 08 to 20 Monday to Friday grid`() {
        val slots = listOf(slot("a", 1, 10 * 60, 12 * 60))

        assertEquals(listOf(1, 2, 3, 4, 5), TimetableLayout.weekdays(slots))
        assertEquals(8 until 20, TimetableLayout.visibleHours(slots))
    }

    @Test
    fun `weekend columns appear when a slot falls there`() {
        val slots = listOf(slot("block", 6, 9 * 60, 16 * 60), slot("sun", 7, 10 * 60, 12 * 60))

        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), TimetableLayout.weekdays(slots))
        assertEquals(listOf(1, 2, 3, 4, 5, 6), TimetableLayout.weekdays(slots.take(1)))
    }

    @Test
    fun `early and late slots widen the grid to whole hours`() {
        val slots = listOf(slot("lab", 2, 7 * 60 + 30, 9 * 60), slot("evening", 3, 20 * 60 + 15, 21 * 60 + 45))

        assertEquals(7 until 22, TimetableLayout.visibleHours(slots))
    }

    @Test
    fun `overlapping slots get lanes side by side`() {
        val slots = listOf(
            slot("a", 1, 10 * 60, 12 * 60),
            slot("b", 1, 11 * 60, 13 * 60),
            slot("c", 1, 12 * 60, 14 * 60), // overlaps b only; reuses a's lane
            slot("d", 1, 15 * 60, 16 * 60), // alone again
        )

        val lanes = TimetableLayout.lanes(slots)

        assertEquals(TimetableLayout.Lane(0, 2), lanes["a"])
        assertEquals(TimetableLayout.Lane(1, 2), lanes["b"])
        assertEquals(TimetableLayout.Lane(0, 2), lanes["c"])
        assertEquals(TimetableLayout.Lane(0, 1), lanes["d"])
    }

    @Test
    fun `slots at the very same time never share a lane`() {
        val slots = (1..3).map { slot("s$it", 4, 8 * 60, 10 * 60) }

        val lanes = TimetableLayout.lanes(slots)

        assertEquals(setOf(0, 1, 2), lanes.values.map { it.index }.toSet())
        assertEquals(setOf(3), lanes.values.map { it.count }.toSet())
    }

    private fun slot(id: String, weekday: Int, start: Int, end: Int) = ScheduleSlot(
        id = id,
        orgId = "org",
        title = id,
        weekday = weekday,
        startMinutes = start,
        endMinutes = end,
        location = null,
    )
}
