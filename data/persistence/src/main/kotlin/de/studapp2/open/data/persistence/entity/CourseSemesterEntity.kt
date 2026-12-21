// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index

/**
 * Course ↔ semester membership: the course was listed by the server for that
 * semester. A course can belong to several semesters (unlimited courses, study
 * groups), so the membership is kept apart from [CourseEntity] and each
 * semester sync replaces only its own set.
 */
@Entity(
    tableName = "course_semesters",
    primaryKeys = ["orgId", "semesterId", "courseId"],
    indices = [Index("courseId")],
)
data class CourseSemesterEntity(val orgId: String, val semesterId: String, val courseId: String)
