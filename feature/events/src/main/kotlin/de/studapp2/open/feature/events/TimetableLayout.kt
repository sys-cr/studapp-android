// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import de.studapp2.open.core.domain.ScheduleSlot

/**
 * Where the weekly timetable puts its slots – shared by the screen and the PDF.
 *
 * A fixed Mon–Fri × 08–20 grid would drop every weekend slot (block courses,
 * weekend seminars), push a 07:30 lab onto the 08:00 line, leave a 20:15
 * seminar outside the grid and draw two slots at the same time on top of each
 * other, so one of them could not be seen or tapped. Mirrors the iOS
 * `ScheduleWeekProjection` for days and hours; overlapping slots additionally
 * share their column side by side.
 */
internal object TimetableLayout {
    /** Default first hour of the grid; widened for earlier slots. */
    const val DEFAULT_FIRST_HOUR = 8

    /** Default end hour of the grid; widened for later slots. */
    const val DEFAULT_END_HOUR = 20

    /** Shortest block drawn, so a very short slot stays readable and tappable. */
    const val MIN_BLOCK_MINUTES = 30

    private const val MINUTES_PER_HOUR = 60
    private const val HOURS_PER_DAY = 24
    private const val FRIDAY = 5
    private val WEEK = 1..7

    /**
     * Hours shown: `first` until `end` (exclusive), 08–20 widened to whole
     * hours so every slot fits.
     */
    fun visibleHours(slots: List<ScheduleSlot>): IntRange {
        var first = DEFAULT_FIRST_HOUR
        var end = DEFAULT_END_HOUR
        slots.forEach { slot ->
            first = minOf(first, slot.startMinutes.coerceIn(0, HOURS_PER_DAY * MINUTES_PER_HOUR) / MINUTES_PER_HOUR)
            val last = displayEnd(slot).coerceAtMost(HOURS_PER_DAY * MINUTES_PER_HOUR)
            end = maxOf(end, (last + MINUTES_PER_HOUR - 1) / MINUTES_PER_HOUR)
        }
        return first until end.coerceAtMost(HOURS_PER_DAY)
    }

    /** ISO weekdays shown: Monday to Friday always, Saturday and Sunday only when a slot falls on them. */
    fun weekdays(slots: List<ScheduleSlot>): List<Int> =
        WEEK.filter { day -> day <= FRIDAY || slots.any { it.weekday == day } }

    /** Minute the block of [slot] ends at: never before its start plus [MIN_BLOCK_MINUTES]. */
    fun displayEnd(slot: ScheduleSlot): Int = maxOf(slot.endMinutes, slot.startMinutes + MIN_BLOCK_MINUTES)

    /**
     * Horizontal place of a block inside its day column.
     *
     * @property index Lane of the block, 0 = leftmost.
     * @property count Lanes of the group of overlapping blocks it belongs to.
     */
    data class Lane(val index: Int, val count: Int)

    /**
     * Lanes for the slots of ONE day: blocks that overlap in time get separate
     * lanes, and every block of an overlapping group shares its width evenly.
     */
    fun lanes(daySlots: List<ScheduleSlot>): Map<String, Lane> {
        val result = mutableMapOf<String, Lane>()
        val group = mutableListOf<Pair<ScheduleSlot, Int>>()
        val laneEnds = mutableListOf<Int>()
        var groupEnd = Int.MIN_VALUE
        fun closeGroup() {
            group.forEach { (slot, index) -> result[slot.id] = Lane(index, laneEnds.size) }
            group.clear()
            laneEnds.clear()
        }
        daySlots.sortedWith(compareBy({ it.startMinutes }, { displayEnd(it) }, { it.id })).forEach { slot ->
            if (slot.startMinutes >= groupEnd) {
                closeGroup()
                groupEnd = Int.MIN_VALUE
            }
            val free = laneEnds.indexOfFirst { it <= slot.startMinutes }
            val index = if (free >= 0) free else laneEnds.size.also { laneEnds += 0 }
            laneEnds[index] = displayEnd(slot)
            group += slot to index
            groupEnd = maxOf(groupEnd, displayEnd(slot))
        }
        closeGroup()
        return result
    }
}
