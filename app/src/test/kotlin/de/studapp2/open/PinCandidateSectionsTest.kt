// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.Course
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The pin editor offers the current semester's courses plus every study group. */
class PinCandidateSectionsTest {

    private fun course(id: String, isStudyGroup: Boolean = false) = Course(
        id = id, number = null, title = id, subtitle = null, description = null, courseType = null,
        location = null, semesterId = null, orgId = "org", isStudyGroup = isStudyGroup,
    )

    @Test
    fun `study groups outside the current semester are still offered, once`() {
        val sections = pinCandidateSections(
            semesterCourses = listOf(course("lecture"), course("groupNow", isStudyGroup = true)),
            studyGroups = listOf(course("groupNow", isStudyGroup = true), course("groupOld", isStudyGroup = true)),
        )

        assertEquals(listOf("lecture"), sections.courses.map { it.id })
        assertEquals(listOf("groupNow", "groupOld"), sections.studyGroups.map { it.id })
    }

    @Test
    fun `no study groups leaves the study group section empty`() {
        val sections = pinCandidateSections(listOf(course("a"), course("b")), emptyList())

        assertEquals(listOf("a", "b"), sections.courses.map { it.id })
        assertEquals(emptyList<Course>(), sections.studyGroups)
    }

    @Test
    fun `a pinned course from an earlier semester is offered in the courses section until unpinned`() {
        val current = listOf(course("lecture"))
        val groups = listOf(course("group", isStudyGroup = true))
        val pastPinned = course("pastSeminar")

        val whilePinned = pinCandidateSections(current, groups, pinnedCourses = listOf(pastPinned))
        assertEquals(listOf("lecture", "pastSeminar"), whilePinned.courses.map { it.id })
        assertEquals(listOf("group"), whilePinned.studyGroups.map { it.id })

        val afterUnpin = pinCandidateSections(current, groups, pinnedCourses = emptyList())
        assertEquals(listOf("lecture"), afterUnpin.courses.map { it.id })
    }

    @Test
    fun `pinned courses already offered are not listed twice and pinned study groups stay in their section`() {
        val sections = pinCandidateSections(
            semesterCourses = listOf(course("lecture")),
            studyGroups = listOf(course("group", isStudyGroup = true)),
            pinnedCourses = listOf(course("lecture"), course("group", isStudyGroup = true)),
        )

        assertEquals(listOf("lecture"), sections.courses.map { it.id })
        assertEquals(listOf("group"), sections.studyGroups.map { it.id })
    }
}
