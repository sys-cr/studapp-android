// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import de.studapp2.open.core.domain.ScheduleSlot

/** One recurring slot of one semester; the same cycle can recur in several semesters. */
@Entity(
    tableName = "schedule_slots",
    primaryKeys = ["id", "semesterId"],
    indices = [Index("orgId", "semesterId")],
)
data class ScheduleSlotEntity(
    val id: String,
    val orgId: String,
    val semesterId: String,
    val title: String,
    val weekday: Int,
    val startMinutes: Int,
    val endMinutes: Int,
    val location: String?,
    val courseId: String? = null,
) {
    fun toDomain() = ScheduleSlot(
        id = id,
        orgId = orgId,
        title = title,
        weekday = weekday,
        startMinutes = startMinutes,
        endMinutes = endMinutes,
        location = location,
        courseId = courseId,
    )
}
