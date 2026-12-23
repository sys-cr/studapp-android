// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.Course

/**
 * A cached course. [semesterId] only records the semester the course was last
 * listed for; which semesters a course belongs to is kept in
 * [CourseSemesterEntity] and every per-semester read goes through that.
 */
@Entity(
    tableName = "courses",
    indices = [
        Index("semesterId"),
        Index("orgId"),
    ],
)
data class CourseEntity(
    @PrimaryKey val id: String,
    val number: String?,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val courseType: String?,
    val location: String?,
    val semesterId: String?,
    val orgId: String,
    val colorGroup: Int?,
    val isStudyGroup: Boolean = false,
    @ColumnInfo(defaultValue = "0") val colorChosen: Boolean = false,
    val avatarUrl: String? = null,
) {
    fun toDomain() = Course(
        id = id, number = number, title = title, subtitle = subtitle,
        description = description, courseType = courseType, location = location,
        semesterId = semesterId, orgId = orgId, colorGroup = colorGroup, colorChosen = colorChosen,
        isStudyGroup = isStudyGroup,
        avatarUrl = avatarUrl,
    )

    companion object {
        fun fromDomain(c: Course) = CourseEntity(
            id = c.id, number = c.number, title = c.title, subtitle = c.subtitle,
            description = c.description, courseType = c.courseType, location = c.location,
            semesterId = c.semesterId, orgId = c.orgId, colorGroup = c.colorGroup, colorChosen = c.colorChosen,
            isStudyGroup = c.isStudyGroup,
            avatarUrl = c.avatarUrl,
        )
    }
}
