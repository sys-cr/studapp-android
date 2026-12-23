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

/** Days the list reaches back; past sessions are folded away until the user asks for them. */
internal const val LIST_DAYS_BACK = 30L

private const val SECONDS_PER_DAY = 24L * 3_600

/**
 * Time window of the events list, epoch seconds, both bounds inclusive.
 * Events overlapping it are listed, so one that is running at [from] is in.
 */
internal data class EventListWindow(val from: Long, val until: Long)

/**
 * The list window at [nowSeconds]: the last 30 days and everything ahead that
 * the sync stored. Like the iOS list, the upcoming part is not cut short; the
 * past part only shows when the user unfolds it.
 */
internal fun eventListWindow(nowSeconds: Long): EventListWindow = EventListWindow(
    from = nowSeconds - LIST_DAYS_BACK * SECONDS_PER_DAY,
    until = Long.MAX_VALUE,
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
 * Drops repeats of the same occurrence, keyed by id and start: some sites send
 * one id for every date of a weekly cycle, so the id alone is not unique.
 */
internal fun distinctOccurrences(events: List<Event>): List<Event> = events.distinctBy { it.id to it.start }

/**
 * The day sections split at [nowSeconds] (iOS `EventsDaySection.splitByTime`):
 * [future] holds what has not ended yet, ascending, so the next session is on
 * top; [past] holds what is over, newest day first.
 */
internal data class EventSplit(val future: List<EventDaySection>, val past: List<EventDaySection>)

internal fun splitByTime(sections: List<EventDaySection>, nowSeconds: Long): EventSplit {
    val future = mutableListOf<EventDaySection>()
    val past = mutableListOf<EventDaySection>()
    sections.forEach { section ->
        val (upcoming, over) = section.events.partition { it.end >= nowSeconds }
        if (upcoming.isNotEmpty()) future += section.copy(events = upcoming)
        if (over.isNotEmpty()) past += section.copy(events = over)
    }
    return EventSplit(future, past.sortedByDescending { it.dayKey })
}

/**
 * Section the "jump to today" entry scrolls to: today, else the first section
 * shown. Null when nothing is shown, so the entry does nothing.
 */
internal fun jumpTargetSection(displayed: List<EventDaySection>): Int? =
    displayed.indexOfFirst { it.bucket == DayBucket.TODAY }.takeIf { it >= 0 }
        ?: 0.takeIf { displayed.isNotEmpty() }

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
