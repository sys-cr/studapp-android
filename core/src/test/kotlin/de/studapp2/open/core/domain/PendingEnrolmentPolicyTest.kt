// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The rules the list of open enrolments follows: how many are followed, how
 * often one is read, and what leaves the list.
 */
class PendingEnrolmentPolicyTest {

    private val now = 1_800_000_000L

    private fun enrolment(id: String, startedAt: Long = now, checked: Long? = null) =
        PendingEnrolment(courseId = id, courseTitle = "Course $id", startedAt = startedAt, lastCheckedAt = checked)

    @Test
    fun `a new enrolment goes to the front`() {
        val list = PendingEnrolmentPolicy.adding(
            enrolment("c2", startedAt = now),
            to = listOf(enrolment("c1", startedAt = now - 100)),
        )

        assertEquals(listOf("c2", "c1"), list.map { it.courseId })
    }

    @Test
    fun `signing up again renews the row instead of adding one`() {
        val list = PendingEnrolmentPolicy.adding(
            enrolment("c1", startedAt = now),
            to = listOf(enrolment("c1", startedAt = now - 5_000, checked = now - 1_000)),
        )

        assertEquals(1, list.size)
        assertEquals(now, list.single().startedAt)
        assertNull(list.single().lastCheckedAt, "the renewed row is due again")
    }

    @Test
    fun `beyond the limit the oldest drops out`() {
        val many = (1..PendingEnrolmentPolicy.LIMIT).map { enrolment("c$it", startedAt = now - it) }

        val list = PendingEnrolmentPolicy.adding(enrolment("new", startedAt = now), to = many)

        assertEquals(PendingEnrolmentPolicy.LIMIT, list.size)
        assertEquals("new", list.first().courseId)
        assertTrue(list.none { it.courseId == "c${PendingEnrolmentPolicy.LIMIT}" }, "the oldest is gone")
    }

    @Test
    fun `a course that came through leaves the list`() {
        val list = PendingEnrolmentPolicy.removing(
            courseIds = setOf("c1"),
            from = listOf(enrolment("c1"), enrolment("c2")),
        )

        assertEquals(listOf("c2"), list.map { it.courseId })
    }

    @Test
    fun `a row never read is due, one read today is not`() {
        val due = PendingEnrolmentPolicy.due(
            listOf(
                enrolment("never"),
                enrolment("today", checked = now - 60),
                enrolment("yesterday", checked = now - PendingEnrolmentPolicy.CHECK_INTERVAL_SECONDS),
            ),
            now = now,
        )

        assertEquals(listOf("never", "yesterday"), due.map { it.courseId })
    }

    @Test
    fun `a clock set back leaves the row due rather than silent`() {
        val due = PendingEnrolmentPolicy.due(listOf(enrolment("c1", checked = now + 10_000)), now = now)

        assertEquals(listOf("c1"), due.map { it.courseId })
    }

    @Test
    fun `only the rows that were read carry the new stamp`() {
        val list = PendingEnrolmentPolicy.marking(
            courseIds = setOf("c1"),
            checkedAt = now,
            list = listOf(enrolment("c1"), enrolment("c2")),
        )

        assertEquals(now, list.first { it.courseId == "c1" }.lastCheckedAt)
        assertNull(list.first { it.courseId == "c2" }.lastCheckedAt)
    }
}
