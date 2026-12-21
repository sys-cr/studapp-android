// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.PendingEnrolmentPolicy
import de.studapp2.open.core.repository.AppPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One background run over the open enrolments: what it reads, what it writes
 * and when it says a place came through.
 */
class EnrolmentPollerTest {

    private val org = "studip.example.org"
    private val now = 1_800_000_000L
    private val stored = MutableStateFlow<List<PendingEnrolment>>(emptyList())
    private val announced = mutableListOf<List<String>>()

    private val prefs: AppPreferences = mockk(relaxed = true) {
        every { pendingEnrolments(org) } returns stored
        coEvery { setPendingEnrolments(org, any()) } answers { stored.value = secondArg() }
    }

    private fun poll(
        enrolled: Set<String>? = emptySet(),
        signedIn: Boolean = true,
        at: Long = now,
    ): EnrolmentPollOutcome = runBlocking {
        EnrolmentPoller(
            prefs = prefs,
            enrolledCourseIds = { enrolled },
            stillSignedIn = { signedIn },
            announce = { titles -> announced += titles },
        ).poll(org, at)
    }

    private fun row(id: String, checked: Long? = null) =
        PendingEnrolment(courseId = id, courseTitle = "Course $id", startedAt = now - 10_000, lastCheckedAt = checked)

    @Test
    fun `without a followed course nothing is read`() {
        assertEquals(EnrolmentPollOutcome.NothingTracked, poll())
        assertEquals(emptyList<List<String>>(), announced)
    }

    @Test
    fun `a row read today is left alone`() {
        stored.value = listOf(row("c1", checked = now - 60))

        assertEquals(EnrolmentPollOutcome.NotDue, poll())
    }

    @Test
    fun `a place that came through is announced and leaves the list`() {
        stored.value = listOf(row("c1"), row("c2"))

        assertEquals(EnrolmentPollOutcome.Announced(1), poll(enrolled = setOf("c1")))

        assertEquals(listOf(listOf("Course c1")), announced)
        assertEquals(listOf("c2"), stored.value.map { it.courseId })
        assertEquals("the row that stays was read", now, stored.value.single().lastCheckedAt)
    }

    @Test
    fun `a membership that has not arrived only moves the stamp`() {
        stored.value = listOf(row("c1"))

        assertEquals(EnrolmentPollOutcome.NothingNew, poll(enrolled = setOf("other")))

        assertEquals(now, stored.value.single().lastCheckedAt)
        assertEquals(emptyList<List<String>>(), announced)
    }

    @Test
    fun `a failed read keeps the row due instead of waiting another day`() {
        stored.value = listOf(row("c1"))

        assertEquals(EnrolmentPollOutcome.Unavailable, poll(enrolled = null))

        assertEquals(
            "nothing was written, so the next run covers the gap",
            listOf("c1"),
            PendingEnrolmentPolicy.due(stored.value, now).map { it.courseId },
        )
    }

    @Test
    fun `a sign-out during the run writes nothing`() {
        stored.value = listOf(row("c1"))

        assertEquals(EnrolmentPollOutcome.SignedOut, poll(enrolled = setOf("c1"), signedIn = false))

        assertEquals(listOf("c1"), stored.value.map { it.courseId })
        assertEquals(emptyList<List<String>>(), announced)
    }
}
