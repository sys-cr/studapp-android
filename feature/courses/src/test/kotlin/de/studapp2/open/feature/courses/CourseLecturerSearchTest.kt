// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** When the course search asks Stud.IP for lecturers, and how often. */
@OptIn(ExperimentalCoroutinesApi::class)
class CourseLecturerSearchTest {
    private val asked = mutableListOf<String>()
    private val failing = mutableSetOf<String>()
    private var running = 0
    private var mostAtOnce = 0

    private fun TestScope.search() = CourseLecturerSearch(this) { id ->
        asked += id
        running++
        mostAtOnce = maxOf(mostAtOnce, running)
        delay(REQUEST_MILLIS)
        running--
        if (id in failing) null else listOf("Prof. $id")
    }

    @Test
    fun `asks nothing without a search or for a very short one`() = runTest {
        val search = search()

        search.search("", listOf("a"))
        search.search(" ab ", listOf("a"))
        advanceUntilIdle()

        assertTrue(asked.isEmpty())
        assertFalse(search.state.value.isLoading)
    }

    @Test
    fun `asks once typing pauses and then remembers the names`() = runTest {
        val search = search()

        search.search("lov", listOf("a", "b"))
        advanceTimeBy(100)
        search.search("love", listOf("a", "b"))
        assertTrue(search.state.value.isLoading)
        assertTrue(asked.isEmpty())
        advanceUntilIdle()
        search.search("turing", listOf("a", "b"))
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), asked)
        assertEquals(mapOf("a" to listOf("Prof. a"), "b" to listOf("Prof. b")), search.state.value.byCourse)
        assertFalse(search.state.value.isLoading)
    }

    @Test
    fun `asks for a few courses at a time`() = runTest {
        val search = search()

        search.search("love", List(10) { "c$it" })
        advanceUntilIdle()

        assertEquals(10, search.state.value.byCourse.size)
        assertEquals(3, mostAtOnce)
    }

    @Test
    fun `a course that failed is asked again by the next search`() = runTest {
        val search = search()
        failing += "b"

        search.search("love", listOf("a", "b"))
        advanceUntilIdle()
        assertEquals(setOf("a"), search.state.value.byCourse.keys)
        assertFalse(search.state.value.isLoading)

        failing.clear()
        search.search("lovel", listOf("a", "b"))
        advanceUntilIdle()

        assertEquals(listOf("a", "b", "b"), asked)
        assertEquals(setOf("a", "b"), search.state.value.byCourse.keys)
    }

    @Test
    fun `clearing the search stops asking`() = runTest {
        val search = search()

        search.search("love", List(10) { "c$it" })
        advanceTimeBy(450)
        search.search("", List(10) { "c$it" })
        advanceUntilIdle()

        assertEquals(3, asked.size)
        assertFalse(search.state.value.isLoading)
    }

    private companion object {
        const val REQUEST_MILLIS = 200L
    }
}
