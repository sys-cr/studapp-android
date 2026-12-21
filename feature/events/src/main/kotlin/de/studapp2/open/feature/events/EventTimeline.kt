// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import de.studapp2.open.core.domain.Event
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// Time logic of the events screen, kept out of the composables so it can be
// tested with an injected "now" instead of the wall clock.

/** Days the list reaches ahead. */
internal const val LIST_DAYS_AHEAD = 14L

/** Days the list reaches back when past events are shown. */
internal const val LIST_DAYS_BACK = 30L

private const val SECONDS_PER_DAY = 24L * 3_600

/**
 * Time window of the events list, epoch seconds, both bounds inclusive.
 * Events overlapping it are listed, so one that is running at [from] is in.
 */
internal data class EventListWindow(val from: Long, val until: Long)

/** The list window at [nowSeconds]: from now (or 30 days back) to two weeks ahead. */
internal fun eventListWindow(nowSeconds: Long, showPast: Boolean): EventListWindow = EventListWindow(
    from = if (showPast) nowSeconds - LIST_DAYS_BACK * SECONDS_PER_DAY else nowSeconds,
    until = nowSeconds + LIST_DAYS_AHEAD * SECONDS_PER_DAY,
)

/** A day bucket label for the event list section header (mirrors iOS DayBucket). */
internal enum class DayBucket { TODAY, TOMORROW, YESTERDAY, OTHER }

internal data class EventDaySection(val dayKey: Long, val bucket: DayBucket, val events: List<Event>)

/**
 * Groups a flat event list into day sections (by start day in [zone]) with a
 * today/tomorrow/yesterday/weekday bucket – the Android equivalent of iOS
 * EventsDaySection.grouping. Sections and the events inside are ascending.
 */
internal fun groupEventsByDay(events: List<Event>, today: LocalDate, zone: ZoneId): List<EventDaySection> =
    events.groupBy { Instant.ofEpochSecond(it.start).atZone(zone).toLocalDate() }
        .toSortedMap()
        .map { (date, evts) ->
            val bucket = when (date) {
                today -> DayBucket.TODAY
                today.plusDays(1) -> DayBucket.TOMORROW
                today.minusDays(1) -> DayBucket.YESTERDAY
                else -> DayBucket.OTHER
            }
            EventDaySection(date.atStartOfDay(zone).toEpochSecond(), bucket, evts.sortedBy { it.start })
        }

/**
 * Flat list index of the "jump to today" target: the header of the first
 * section that still has a running or upcoming event (the first section when
 * everything is over). Each section is one header plus its events.
 */
internal fun jumpTargetIndex(sections: List<EventDaySection>, nowSeconds: Long): Int {
    val target = sections.indexOfFirst { section -> section.events.any { it.end >= nowSeconds } }.coerceAtLeast(0)
    return sections.take(target).sumOf { 1 + it.events.size }
}

/**
 * The event a timetable-slot tap opens: the running or next occurrence of the
 * slot's course, else its most recent past one; null when the list has none
 * (the caller then opens the course). A session that has started is still the
 * one the user means – the tap must not jump to next week's.
 */
internal fun slotTargetEvent(events: List<Event>, courseId: String?, nowSeconds: Long): Event? {
    if (courseId == null) return null
    val courseEvents = events.filter { it.courseId == courseId }
    return courseEvents.filter { it.end >= nowSeconds }.minByOrNull { it.start }
        ?: courseEvents.maxByOrNull { it.start }
}
