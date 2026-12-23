// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.FileRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CourseFileGroupTest {
    private val algorithms = course("c1", "Algorithms")
    private val algebra = course("c2", "Linear Algebra")
    private val empty = course("c3", "Ethics")

    @Test
    fun dropsCoursesWithoutFilesAndPutsTheNewestBlockFirst() {
        val groups = groupCourseFiles(
            listOf(
                algorithms to listOf(file("a1", "Slides.pdf", 10), file("a2", "Sheet.pdf", 30)),
                empty to emptyList(),
                algebra to listOf(file("b1", "Script.pdf", 40)),
            ),
        )

        assertEquals(listOf("c2", "c1"), groups.map { it.course.id })
        assertEquals(listOf("a2", "a1"), groups[1].files.map { it.id })
    }

    @Test
    fun blankQueryKeepsEveryBlock() {
        val groups = sampleGroups()

        assertSame(groups, filterCourseFiles(groups, "  "))
    }

    @Test
    fun matchingCourseTitleKeepsAllItsFiles() {
        val filtered = filterCourseFiles(sampleGroups(), "algebra")

        assertEquals(listOf("c2"), filtered.map { it.course.id })
        assertEquals(2, filtered.single().files.size)
    }

    @Test
    fun otherwiseOnlyMatchingFilesStayAndEmptyBlocksGo() {
        val filtered = filterCourseFiles(sampleGroups(), "SHEET")

        assertEquals(listOf("c1"), filtered.map { it.course.id })
        assertEquals(listOf("a2"), filtered.single().files.map { it.id })
    }

    private fun sampleGroups() = listOf(
        CourseFileGroup(algorithms, listOf(file("a1", "Slides.pdf", 10), file("a2", "Sheet 2.pdf", 20))),
        CourseFileGroup(algebra, listOf(file("b1", "Script.pdf", 30), file("b2", "Notes.pdf", 40))),
    )

    private fun course(id: String, title: String) = Course(
        id = id,
        number = null,
        title = title,
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = "s1",
        orgId = "org",
    )

    private fun file(id: String, name: String, mkdate: Long) = FileRef(
        id = id,
        name = name,
        description = null,
        mimeType = "application/pdf",
        size = 1L,
        mkdate = mkdate,
        chdate = mkdate,
        folderId = "f",
        courseId = null,
        downloadUrl = null,
        orgId = "org",
    )
}
