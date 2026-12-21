// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.snapshots.SnapshotStateList
import de.studapp2.open.core.domain.Course
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * The folder stack and the browsed catalogue course must survive an Activity
 * recreation, so both savers have to round-trip losslessly.
 */
class NavigationStateSaverTest {

    private val scope = SaverScope { true }

    private fun <T> roundTrip(saver: Saver<T, Any>, value: T): T? {
        val saved = with(saver) { scope.save(value) }
        assertNotNull(saved, "saver produced no state")
        return saver.restore(saved!!)
    }

    /** What the saver stores; null means nothing is saved and the initial value is rebuilt. */
    private fun <T> savedState(saver: Saver<T, Any>, value: T): Any? = with(saver) { scope.save(value) }

    @Test
    fun `folder stack round-trips every level including the course root`() {
        val stack: SnapshotStateList<FolderNav> = mutableStateListOf(
            FolderNav(courseId = "c1", folderId = null, title = "Meine Dateien"),
            FolderNav(courseId = "c1", folderId = "f9", title = "Folien · Woche 1"),
        )

        val restored = roundTrip(FolderStackSaver, stack)

        assertEquals(stack.toList(), restored?.toList())
        assertNull(restored?.first()?.folderId, "course root must stay a null folder id")
    }

    @Test
    fun `empty folder stack saves nothing so recreation starts from an empty stack`() {
        assertNull(savedState(FolderStackSaver, mutableStateListOf<FolderNav>()))
    }

    @Test
    fun `restored folder stack is still observable`() {
        val restored = roundTrip(FolderStackSaver, mutableStateListOf(FolderNav("c1", null, "Root")))

        restored?.add(FolderNav("c1", "f1", "Sub"))
        assertEquals(2, restored?.size)
    }

    @Test
    fun `catalogue course round-trips all fields and keeps nulls null`() {
        val course = Course(
            id = "c42",
            number = null,
            title = "Einführung in die Informatik",
            subtitle = "Vorlesung",
            description = null,
            courseType = "Vorlesung",
            location = "Hörsaal 1",
            semesterId = "s1",
            orgId = "org1",
            colorGroup = 3,
        )

        assertEquals(course, roundTrip(CourseSaver, course))
    }

    @Test
    fun `catalogue study group keeps its study group flag`() {
        val group = Course(
            id = "g1",
            number = null,
            title = "Lerngruppe Analysis",
            subtitle = null,
            description = null,
            courseType = null,
            location = null,
            semesterId = null,
            orgId = "org1",
            isStudyGroup = true,
        )

        assertEquals(group, roundTrip(CourseSaver, group))
    }

    @Test
    fun `no catalogue course saves nothing so recreation starts without a selection`() {
        assertNull(savedState(CourseSaver, null))
    }
}
