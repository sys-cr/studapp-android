// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A recurring weekly timetable slot (Stud.IP `seminar-cycle-dates`), mirroring the
 * iOS `ScheduleSlot`. Times are stored as minutes-since-midnight for easy grid layout.
 *
 * @property id Stud.IP cycle-date id.
 * @property orgId Organization the slot was synced from.
 * @property title Raw slot title.
 * @property weekday ISO weekday, 1 = Monday … 7 = Sunday.
 * @property startMinutes start time in minutes since midnight.
 * @property endMinutes end time in minutes since midnight.
 * @property location room or place, if known.
 */
data class ScheduleSlot(
    val id: String,
    val orgId: String,
    val title: String,
    val weekday: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val location: String?,
    /** Course this slot belongs to (`seminar-cycle-dates.course`), or null for
     *  personal blocks. Drives the block colour and slot-tap → event detail. */
    val courseId: String? = null,
) {
    /** Display title with the internal Stud.IP course code stripped (mirrors iOS). */
    val displayTitle: String get() = EventTitleCleaner.clean(title)
}
