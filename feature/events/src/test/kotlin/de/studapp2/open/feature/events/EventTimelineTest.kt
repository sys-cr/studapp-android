// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import de.studapp2.open.core.domain.Event
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.random.Random

class EventTimelineTest {

    @Test
    fun `the list window starts now and reaches two weeks ahead`() {
        assertEquals(EventListWindow(NOON, NOON + 14 * DAY), eventListWindow(NOON, showPast = false))
        assertEquals(EventListWindow(NOON - 30 * DAY, NOON + 14 * DAY), eventListWindow(NOON, showPast = true))
    }

    @Test
    fun `a lecture 10 15 to 11 45 is in the window opened at 10 30`() {
        val lecture = event("l", start = at(10, 15), end = at(11, 45))
        val window = eventListWindow(at(10, 30), showPast = false)

        assertTrue(lecture.overlaps(window.from, window.until))
        assertTrue(lecture.isOngoing(at(10, 30)))
        assertFalse(lecture.isOngoing(at(11, 46)))
    }

    @Test
    fun `a slot tap opens the running session, not next week's`() {
        val running = event("now", start = at(10, 15), end = at(11, 45), courseId = "c")
        val nextWeek = event("next", start = at(10, 15) + 7 * DAY, end = at(11, 45) + 7 * DAY, courseId = "c")
        val other = event("other", start = at(10, 20), end = at(11, 0), courseId = "x")

        assertEquals(running, slotTargetEvent(listOf(nextWeek, running, other), "c", at(10, 30)))
    }

    @Test
    fun `a slot tap falls back to the latest past session, then to nothing`() {
        val first = event("first", start = at(8, 0) - 7 * DAY, end = at(9, 0) - 7 * DAY, courseId = "c")
        val last = event("last", start = at(8, 0), end = at(9, 0), courseId = "c")

        assertEquals(last, slotTargetEvent(listOf(first, last), "c", at(10, 30)))
        assertNull(slotTargetEvent(listOf(first, last), "unknown", at(10, 30)))
        assertNull(slotTargetEvent(listOf(first, last), null, at(10, 30)))
    }

    @Test
    fun `days are grouped ascending with today, tomorrow and yesterday buckets`() {
        val today = LocalDate.of(2026, 5, 28)
        val events = listOf(
            event("tomorrow", start = at(9, 0) + DAY, end = at(10, 0) + DAY),
            event("today-late", start = at(14, 0), end = at(15, 0)),
            event("today-early", start = at(8, 0), end = at(9, 0)),
            event("yesterday", start = at(9, 0) - DAY, end = at(10, 0) - DAY),
            event("later", start = at(9, 0) + 5 * DAY, end = at(10, 0) + 5 * DAY),
        )

        val sections = groupEventsByDay(events, today, UTC)

        assertEquals(
            listOf(DayBucket.YESTERDAY, DayBucket.TODAY, DayBucket.TOMORROW, DayBucket.OTHER),
            sections.map { it.bucket },
        )
        assertEquals(listOf("today-early", "today-late"), sections[1].events.map { it.id })
        assertEquals(DAY_START, sections[1].dayKey)
    }

    @Test
    fun `jump to today lands on the first day that is not over`() {
        val sections = groupEventsByDay(
            listOf(
                event("y1", start = at(9, 0) - DAY, end = at(10, 0) - DAY),
                event("y2", start = at(11, 0) - DAY, end = at(12, 0) - DAY),
                event("running", start = at(10, 15), end = at(11, 45)),
            ),
            LocalDate.of(2026, 5, 28),
            UTC,
        )
        // Yesterday's header + two rows precede today's header.
        assertEquals(3, jumpTargetIndex(sections, at(10, 30)))
        // Everything over: the top of the list.
        assertEquals(0, jumpTargetIndex(sections, at(23, 0)))
        assertEquals(0, jumpTargetIndex(emptyList(), at(10, 30)))
    }

    /**
     * Property: the overlap rule matches a brute-force oracle – some second
     * lies both in the event and in the window. Fixed seed, small time domain
     * so the oracle can enumerate.
     */
    @Test
    fun `overlap agrees with a brute-force oracle`() {
        val random = Random(SEED)
        repeat(ROUNDS) {
            val start = random.nextLong(0, 60)
            val end = start + random.nextLong(0, 30)
            val from = random.nextLong(0, 90)
            val until = from + random.nextLong(0, 30)
            val event = event("e", start = start, end = end)
            val oracle = (start..end).any { it in from..until }
            assertEquals(oracle, event.overlaps(from, until), "event [$start,$end] window [$from,$until]")
        }
    }

    /**
     * Property: an event running at "now" is always listed, whatever its
     * length, and an event that ended before now is only listed with past
     * events shown and within thirty days.
     */
    @Test
    fun `running events are always in the list window`() {
        val random = Random(SEED)
        repeat(ROUNDS) {
            val now = NOON + random.nextLong(-DAY, DAY)
            val start = now - random.nextLong(0, 3 * DAY)
            val end = now + random.nextLong(0, 3 * DAY)
            val running = event("r", start = start, end = end)
            val ended = event("x", start = start - 1, end = now - 1 - random.nextLong(0, 40 * DAY))
            for (showPast in listOf(false, true)) {
                val window = eventListWindow(now, showPast)
                assertTrue(running.overlaps(window.from, window.until), "running $running at $now")
                val endedListed = ended.overlaps(window.from, window.until)
                assertEquals(showPast && ended.end >= now - 30 * DAY, endedListed, "ended $ended at $now")
            }
        }
    }

    private fun at(hour: Int, minute: Int): Long = DAY_START + hour * 3_600L + minute * 60L

    private fun event(id: String, start: Long, end: Long, courseId: String? = null) = Event(
        id = id,
        title = id,
        description = null,
        start = start,
        end = end,
        location = null,
        courseId = courseId,
        eventType = null,
        orgId = "org",
    )

    private companion object {
        const val DAY = 86_400L

        // 2026-05-28 00:00 UTC.
        const val DAY_START = 1_779_926_400L
        const val NOON = DAY_START + 12 * 3_600L
        const val SEED = 20_260_926L
        const val ROUNDS = 2_000
        val UTC: ZoneId = ZoneOffset.UTC
    }
}
