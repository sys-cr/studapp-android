// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseCards
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Which cards a course page offers: a card without its ground is absent
 * from the page and from the sheet that arranges it.
 */
class CourseCardCatalogTest {

    private fun course(description: String?) = Course(
        id = "c-1",
        number = null,
        title = "Mediävistik II",
        subtitle = null,
        description = description,
        courseType = null,
        location = null,
        semesterId = null,
        orgId = "org",
    )

    @Test
    fun `a course with everything offers every card`() {
        val catalog = cardCatalogOf(
            course("Quellen und Methoden."),
            announcementCount = 2,
            isLecturer = true,
            hasBlubber = true,
        )

        assertEquals(CourseCards.DEFAULT.map { it.key }.toSet(), catalog)
    }

    @Test
    fun `the plan, the lecturers and the tools are always there`() {
        val catalog = cardCatalogOf(course(null), announcementCount = 0, isLecturer = false, hasBlubber = false)

        assertTrue(CourseCards.SCHEDULE_PLAN in catalog)
        assertTrue(CourseCards.LECTURERS in catalog)
        assertTrue(CourseCards.TOOLS in catalog)
    }

    @Test
    fun `a course without a description offers no description card`() {
        assertFalse(
            CourseCards.DESCRIPTION in
                cardCatalogOf(course("  "), announcementCount = 0, isLecturer = false, hasBlubber = false),
        )
    }

    @Test
    fun `participants are for the people teaching the course`() {
        val asStudent = cardCatalogOf(course(null), announcementCount = 0, isLecturer = false, hasBlubber = false)
        val asLecturer = cardCatalogOf(course(null), announcementCount = 0, isLecturer = true, hasBlubber = false)

        assertFalse(CourseCards.PARTICIPANTS in asStudent)
        assertTrue(CourseCards.PARTICIPANTS in asLecturer)
    }

    @Test
    fun `a site without the chat offers no chat card`() {
        // The page is handed a chat card for every course; only the
        // institution's answer keeps it out of the arrangement.
        val catalog = cardCatalogOf(course(null), announcementCount = 0, isLecturer = false, hasBlubber = false)

        assertFalse(CourseCards.BLUBBER in catalog)
    }
}
