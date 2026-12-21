// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.Event

@Entity(
    tableName = "events",
    indices = [Index("orgId"), Index("courseId"), Index("start")],
)
data class EventEntity(
    @PrimaryKey val id: String,
    val title: String?,
    val description: String?,
    val start: Long,
    val end: Long,
    val location: String?,
    val courseId: String?,
    val eventType: String?,
    val orgId: String,
    val isCancelled: Boolean = false,
    /** Comma-joined event categories (Stud.IP emits an array or a CSV string). */
    val categories: String? = null,
) {
    fun toDomain() = Event(
        id = id, title = title, description = description, start = start,
        end = end, location = location, courseId = courseId,
        eventType = eventType, orgId = orgId, isCancelled = isCancelled,
        categories = categories?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList(),
    )

    companion object {
        fun fromDomain(e: Event) = EventEntity(
            id = e.id, title = e.title, description = e.description, start = e.start,
            end = e.end, location = e.location, courseId = e.courseId,
            eventType = e.eventType, orgId = e.orgId, isCancelled = e.isCancelled,
            categories = e.categories.takeIf { it.isNotEmpty() }?.joinToString(","),
        )
    }
}
