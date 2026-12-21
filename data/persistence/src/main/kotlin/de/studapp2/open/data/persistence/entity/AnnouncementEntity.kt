// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.Announcement

@Entity(
    tableName = "announcements",
    indices = [Index("orgId"), Index("courseId")],
)
data class AnnouncementEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val mkdate: Long,
    val expire: Long?,
    val authorId: String?,
    val courseId: String?,
    val orgId: String,
    val isRead: Boolean = false,
) {
    fun toDomain() = Announcement(
        id = id, title = title, content = content, mkdate = mkdate,
        expire = expire, authorId = authorId, courseId = courseId,
        orgId = orgId, isRead = isRead,
    )

    companion object {
        fun fromDomain(a: Announcement) = AnnouncementEntity(
            id = a.id, title = a.title, content = a.content, mkdate = a.mkdate,
            expire = a.expire, authorId = a.authorId, courseId = a.courseId,
            orgId = a.orgId, isRead = a.isRead,
        )
    }
}
