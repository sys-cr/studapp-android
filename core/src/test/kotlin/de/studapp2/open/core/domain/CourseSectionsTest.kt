// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CourseSectionsTest {

    private fun course(id: String, isStudyGroup: Boolean = false) = Course(
        id = id, number = null, title = id, subtitle = null, description = null, courseType = null,
        location = null, semesterId = null, orgId = "org", isStudyGroup = isStudyGroup,
    )

    @Test
    fun `regular courses come first and study groups get their own section`() {
        val sections = listOf(course("g1", true), course("a"), course("g2", true), course("b")).toCourseSections()

        assertEquals(listOf("a", "b"), sections.courses.map { it.id })
        assertEquals(listOf("g1", "g2"), sections.studyGroups.map { it.id })
        assertEquals(listOf("a", "b", "g1", "g2"), sections.ordered.map { it.id })
        assertTrue(sections.hasStudyGroups)
    }

    @Test
    fun `a list of regular courses only has no study group section`() {
        val sections = listOf(course("a"), course("b")).toCourseSections()

        assertFalse(sections.hasStudyGroups)
        assertEquals(listOf("a", "b"), sections.ordered.map { it.id })
    }
}
