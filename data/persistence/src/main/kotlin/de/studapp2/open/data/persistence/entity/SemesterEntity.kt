// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.Semester

@Entity(tableName = "semesters", indices = [Index("orgId")])
data class SemesterEntity(
    @PrimaryKey val id: String,
    val title: String,
    val token: String,
    val begin: Long,
    val end: Long,
    val isCurrent: Boolean,
    val visible: Boolean,
    val orgId: String,
) {
    fun toDomain() = Semester(
        id = id,
        title = title,
        token = token,
        begin = begin,
        end = end,
        isCurrent = isCurrent,
        visible = visible,
        orgId = orgId,
    )

    companion object {
        fun fromDomain(s: Semester) = SemesterEntity(
            id = s.id,
            title = s.title,
            token = s.token,
            begin = s.begin,
            end = s.end,
            isCurrent = s.isCurrent,
            visible = s.visible,
            orgId = s.orgId,
        )
    }
}
