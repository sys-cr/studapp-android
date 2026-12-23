// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import de.studapp2.open.core.domain.Course
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CourseListFilterTest {
    private val semesters = mapOf("s1" to "Wintersemester 2026/27", "s2" to "Sommersemester 2026")
    private val courses = listOf(
        course("a", "Analysis I", "s1", subtitle = "Vorlesung", number = "INF-101"),
        course("b", "Datenbanken", "s2"),
    )

    @Test
    fun `an empty query keeps every course`() {
        assertEquals(courses, filterCourses(courses, "", semesters))
    }

    @Test
    fun `matches the title and the semester, ignoring case`() {
        assertEquals(listOf("a"), filterCourses(courses, "analysis", semesters).map { it.id })
        assertEquals(listOf("b"), filterCourses(courses, "sommer", semesters).map { it.id })
    }

    @Test
    fun `matches the course number, ignoring case`() {
        assertEquals(listOf("a"), filterCourses(courses, "inf-10", semesters).map { it.id })
        assertEquals(emptyList<Course>(), filterCourses(courses, "INF-202", semesters))
    }

    @Test
    fun `matches the lecturers known so far`() {
        val lecturers = mapOf("b" to listOf("Prof. Dr. Ada Lovelace", "Dr. Alan Turing"))

        assertEquals(listOf("b"), filterCourses(courses, "turing", semesters, lecturers).map { it.id })
        assertEquals(emptyList<Course>(), filterCourses(courses, "Hopper", semesters, lecturers))
    }

    @Test
    fun `does not match the subtitle, like iOS`() {
        assertEquals(emptyList<Course>(), filterCourses(courses, "Vorlesung", semesters))
    }

    private fun course(
        id: String,
        title: String,
        semesterId: String,
        subtitle: String? = null,
        number: String? = null,
    ) = Course(
        id = id,
        number = number,
        title = title,
        subtitle = subtitle,
        description = null,
        courseType = null,
        location = null,
        semesterId = semesterId,
        orgId = "org",
    )
}
