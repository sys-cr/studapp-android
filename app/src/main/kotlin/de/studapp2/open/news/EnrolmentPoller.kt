// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import de.studapp2.open.core.domain.PendingEnrolmentPolicy
import de.studapp2.open.core.repository.AppPreferences
import kotlinx.coroutines.flow.first

/**
 * Reads the memberships of one organisation's open enrolments and announces
 * the places that came through ([EnrolmentPollOutcome]).
 *
 * @property enrolledCourseIds The course ids the person is a member of, `null`
 *   when the memberships could not be read.
 * @property stillSignedIn Asked before anything is written: a sign-out during
 *   the run has removed the list already, and writing it back would resurrect
 *   the previous account's courses.
 * @property announce Called with the titles that came through – the caller
 *   decides whether a notification is wanted at all; the housekeeping happens
 *   either way.
 */
class EnrolmentPoller(
    private val prefs: AppPreferences,
    private val enrolledCourseIds: suspend () -> Set<String>?,
    private val stillSignedIn: suspend () -> Boolean = { true },
    private val announce: (courseTitles: List<String>) -> Unit,
) {

    /** Polls the open enrolments of [orgId] once, at [now] (seconds). */
    suspend fun poll(orgId: String, now: Long): EnrolmentPollOutcome {
        val list = prefs.pendingEnrolments(orgId).first()
        if (list.isEmpty()) return EnrolmentPollOutcome.NothingTracked

        val due = PendingEnrolmentPolicy.due(list, now)
        if (due.isEmpty()) return EnrolmentPollOutcome.NotDue

        val enrolled = enrolledCourseIds() ?: return if (stillSignedIn()) {
            EnrolmentPollOutcome.Unavailable
        } else {
            EnrolmentPollOutcome.SignedOut
        }
        if (!stillSignedIn()) return EnrolmentPollOutcome.SignedOut

        val arrived = due.filter { it.courseId in enrolled }
        val remaining = PendingEnrolmentPolicy.removing(
            courseIds = arrived.map { it.courseId }.toSet(),
            from = PendingEnrolmentPolicy.marking(
                courseIds = due.map { it.courseId }.toSet(),
                checkedAt = now,
                list = list,
            ),
        )
        prefs.setPendingEnrolments(orgId, remaining)

        if (arrived.isEmpty()) return EnrolmentPollOutcome.NothingNew
        announce(arrived.map { it.courseTitle })
        return EnrolmentPollOutcome.Announced(arrived.size)
    }
}
