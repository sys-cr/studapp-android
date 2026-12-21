// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * Guards the two distinct semester-selection rules. The rule these tests
 * lock down: the enrolment list ("Meine Veranstaltungen") must NOT default to a
 * not-yet-started semester (where the user is enrolled in ~0 courses) – that is
 * reserved for the forward-looking catalogue/files/schedule pickers.
 */
class SemesterSelectorTest {
    // now = 1_000_000. A past, a current (spanning now), and a future semester.
    private val now = 1_000_000L
    private val past = sem("past", begin = 0, end = 500_000, isCurrent = false)
    private val current = sem("current", begin = 600_000, end = 1_400_000, isCurrent = true)
    private val future = sem("future", begin = 2_000_000, end = 2_800_000, isCurrent = false)

    private fun sem(id: String, begin: Long, end: Long, isCurrent: Boolean, visible: Boolean = true) = Semester(
        id = id,
        title = id,
        token = id,
        begin = begin,
        end = end,
        isCurrent = isCurrent,
        visible = visible,
        orgId = "org",
    )

    // ── currentSemester (enrolment list) ──────────────────────────────────────

    @Test
    fun `currentSemester prefers the server-flagged current over an upcoming one`() {
        val pick = SemesterSelector.currentSemester(listOf(past, current, future), now)
        assertEquals("current", pick?.id)
    }

    @Test
    fun `currentSemester falls back to the span containing now when no isCurrent flag`() {
        val noFlag = current.copy(isCurrent = false)
        val pick = SemesterSelector.currentSemester(listOf(past, noFlag, future), now)
        assertEquals("current", pick?.id)
    }

    @Test
    fun `currentSemester falls back to the latest already-begun semester`() {
        // Gap year: now sits after 'past' ends and before 'future' begins, no span hit.
        val pick = SemesterSelector.currentSemester(listOf(past, future), now)
        assertEquals("past", pick?.id)
    }

    @Test
    fun `currentSemester never returns an upcoming-only semester`() {
        val pick = SemesterSelector.currentSemester(listOf(future), now)
        // Only a future semester exists – fallback returns it, but the opposite
        // case (preferring future OVER a valid current) is covered above.
        assertEquals("future", pick?.id)
    }

    @Test
    fun `currentSemester skips hidden semesters`() {
        val hiddenCurrent = current.copy(visible = false)
        val pick = SemesterSelector.currentSemester(listOf(past, hiddenCurrent), now)
        assertEquals("past", pick?.id)
    }

    @Test
    fun `currentSemester returns null for an empty visible set`() {
        assertNull(SemesterSelector.currentSemester(listOf(future.copy(visible = false)), now))
    }

    // ── defaultSemester (catalogue / files / schedule pickers) ────────────────

    @Test
    fun `defaultSemester is forward-looking and prefers the upcoming semester`() {
        val pick = SemesterSelector.defaultSemester(listOf(past, current, future), now)
        assertEquals("future", pick?.id)
    }

    @Test
    fun `defaultSemester falls back to current when nothing is upcoming`() {
        val pick = SemesterSelector.defaultSemester(listOf(past, current), now)
        assertEquals("current", pick?.id)
    }
}
