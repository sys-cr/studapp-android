// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A scheduled event (course session or appointment).
 *
 * @property id Stud.IP event id.
 * @property title Raw title, if provided.
 * @property description Optional description text.
 * @property start Start time in epoch seconds.
 * @property end End time in epoch seconds.
 * @property location Room or place, if known.
 * @property courseId Course the event belongs to, or null for personal appointments.
 * @property eventType Stud.IP event type, if known.
 * @property orgId Organization the event was synced from.
 * @property isCancelled Whether the session has been cancelled.
 */
data class Event(
    val id: String,
    val title: String?,
    val description: String?,
    val start: Long,
    val end: Long,
    val location: String?,
    val courseId: String?,
    val eventType: String?,
    val orgId: String,
    val isCancelled: Boolean = false,
    /** Stud.IP event categories (e.g. Vorlesung, Übung), empty when none. */
    val categories: List<String> = emptyList(),
) {
    /** Display title with the internal Stud.IP course code stripped (mirrors iOS). */
    val displayTitle: String? get() = title?.let(EventTitleCleaner::clean)

    /**
     * Whether any part of the event lies in `[from, until]` (epoch seconds, both
     * inclusive). An event that has started but not ended counts: a lecture
     * 10:15–11:45 belongs to a window opening at 10:30. The event store queries
     * with the same rule (`"end" >= from AND start <= until`).
     */
    fun overlaps(from: Long, until: Long): Boolean = end >= from && start <= until

    /** Whether the event is running at [nowSeconds], bounds included. */
    fun isOngoing(nowSeconds: Long): Boolean = nowSeconds in start..end
}

/**
 * Splits upcoming events (sorted by start) into the next session that takes
 * place and all others in their original order. Cancelled sessions never become
 * the next one but stay among the others, so lists can show them with a mark.
 */
fun List<Event>.splitNextSession(): Pair<Event?, List<Event>> {
    val next = firstOrNull { !it.isCancelled } ?: return null to this
    return next to filter { it.id != next.id }
}
