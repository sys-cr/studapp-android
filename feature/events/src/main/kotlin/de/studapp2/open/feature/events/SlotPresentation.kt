// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.compose.ui.graphics.Color
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.theme.StudAppColors
import java.time.LocalDate
import java.time.ZoneId

/**
 * The tone of a timetable block, on screen and on paper. Course-bound slots
 * inherit the user's Stud.IP group colour ([accents]), so the block matches that
 * course everywhere else (course list, home cards, files); personal blocks and
 * courses without a group colour fall back to the hash.
 */
internal fun StudAppColors.slotTone(slot: ScheduleSlot, accents: Map<String, Int?>): Color =
    slot.courseId?.let { colorForCourse(accents[it], it) } ?: colorForCourseId(slot.id)

/** "10:15–11:45" in the clock of the device; [format] shows a time. */
internal fun ScheduleSlot.timeRange(format: LocalizedDateFormat): String {
    val midnight = LocalDate.ofEpochDay(0).atStartOfDay()
    fun text(minutes: Int) = format.formatEpochSeconds(
        midnight.plusMinutes(minutes.toLong()).atZone(ZoneId.systemDefault()).toEpochSecond(),
    )
    return "${text(startMinutes)}–${text(endMinutes)}"
}
