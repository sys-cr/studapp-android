// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/** How long before a session its reminder fires. */
enum class SessionReminderLeadTime(val minutes: Int) {
    Minutes10(10),
    Minutes30(30),
    Hour1(60),
    ;

    /** Lead time in seconds. */
    val seconds: Long get() = minutes * 60L

    companion object {
        /** The stored value, or 30 minutes for anything unknown. */
        fun fromMinutes(minutes: Int?): SessionReminderLeadTime {
            val match = entries.firstOrNull { it.minutes == minutes }
            return match ?: Minutes30
        }
    }
}

/**
 * One planned reminder.
 *
 * @property eventId Session the reminder belongs to.
 * @property fireAt When it fires, epoch seconds.
 * @property start Start of the session, epoch seconds.
 * @property title Session title without the Stud.IP course code.
 * @property location Room, when known.
 * @property leadTime The lead time it was planned with.
 */
data class SessionReminder(
    val eventId: String,
    val fireAt: Long,
    val start: Long,
    val title: String,
    val location: String?,
    val leadTime: SessionReminderLeadTime,
)

/**
 * Which sessions get a reminder, and when. Pure: the app turns the result
 * into scheduled notifications.
 *
 * No reminder for a cancelled session or for one whose reminder time has
 * passed; only the next two weeks, earliest first, capped – the plan is renewed
 * whenever the sessions change, so a short horizon is enough.
 */
object SessionReminderPlan {
    /** How far ahead reminders are planned, in seconds. */
    const val HORIZON_SECONDS: Long = 14L * 24 * 3600

    /** Upper bound on planned reminders (same as iOS, which allows 64 pending). */
    const val MAX_COUNT = 60

    /** The reminders for [events], earliest first. */
    fun reminders(events: List<Event>, now: Long, leadTime: SessionReminderLeadTime): List<SessionReminder> {
        val latestStart = now + HORIZON_SECONDS
        return events
            .asSequence()
            .filter { !it.isCancelled && it.start <= latestStart }
            .map { it.toReminder(leadTime) }
            .filter { it.fireAt > now }
            .sortedWith(compareBy({ it.fireAt }, { it.eventId }))
            .distinctBy { it.eventId }
            .take(MAX_COUNT)
            .toList()
    }

    private fun Event.toReminder(leadTime: SessionReminderLeadTime) = SessionReminder(
        eventId = id,
        fireAt = start - leadTime.seconds,
        start = start,
        title = displayTitle.orEmpty(),
        location = location?.trim()?.takeIf { it.isNotEmpty() },
        leadTime = leadTime,
    )
}
