// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import kotlinx.serialization.Serializable

/**
 * A course the person signed up for on the Stud.IP web page and is still
 * waiting on: a place on a waiting list, a draw, an admission the lecturer has
 * to confirm.
 *
 * The JSON:API carries no enrolment state – no waiting-list position, no draw
 * result. What it does carry is the one fact that matters in the end: whether
 * the person is a member of the course. So the list holds only what is still
 * open, and a row leaves it as soon as the membership appears. There is no
 * status field, because every row in the list has the same status.
 *
 * Kept small on purpose: a course id, its public title for the notification,
 * when the person started, and when the background refresh last looked.
 * Nothing about the admission procedure, which stays in Stud.IP.
 *
 * @property courseId Stud.IP id of the course; one row per course.
 * @property courseTitle Display title at the time of signing up. Course titles
 *   are public – every person with a Stud.IP login reads the course catalogue –
 *   so the notification may name it.
 * @property startedAt When the person left for the Stud.IP web page, in
 *   seconds. Decides which row drops out once the list is full.
 * @property lastCheckedAt When the background refresh last read the
 *   membership, in seconds; `null` before the first look.
 */
@Serializable
data class PendingEnrolment(
    val courseId: String,
    val courseTitle: String,
    val startedAt: Long,
    val lastCheckedAt: Long? = null,
)

/**
 * The rules the list of open enrolments follows. Pure, so the limit and the
 * interval can be tested without a server or a clock.
 */
object PendingEnrolmentPolicy {
    /**
     * How many open enrolments are followed per person. Beyond that the oldest
     * drops out: the list costs one membership read per background run, and
     * someone who signed up for a dozen courses months ago is not waiting on
     * them any more.
     */
    const val LIMIT = 10

    /**
     * How often one row is read at most, in seconds. A draw or a waiting list
     * moves in days, not minutes.
     */
    const val CHECK_INTERVAL_SECONDS = 24L * 60 * 60

    /**
     * [to] with [enrolment] at the front, newest first, cut to [LIMIT].
     *
     * A course already in the list is replaced, so signing up a second time
     * renews the row instead of adding one and keeps it from dropping out
     * ahead of its time.
     */
    fun adding(enrolment: PendingEnrolment, to: List<PendingEnrolment>): List<PendingEnrolment> =
        (listOf(enrolment) + to.filterNot { it.courseId == enrolment.courseId })
            .sortedByDescending { it.startedAt }
            .take(LIMIT)

    /**
     * [from] without the given courses – the membership arrived, or the person
     * is no longer waiting.
     */
    fun removing(courseIds: Set<String>, from: List<PendingEnrolment>): List<PendingEnrolment> =
        from.filterNot { it.courseId in courseIds }

    /**
     * The rows that may be read again at [now] (seconds): never read, or read
     * longer ago than [CHECK_INTERVAL_SECONDS].
     *
     * A [PendingEnrolment.lastCheckedAt] in the future means the clock was set
     * back; the row counts as due, which costs one read and cannot miss a place.
     */
    fun due(list: List<PendingEnrolment>, now: Long): List<PendingEnrolment> = list.filter { enrolment ->
        val checked = enrolment.lastCheckedAt ?: return@filter true
        checked > now || now - checked >= CHECK_INTERVAL_SECONDS
    }

    /** [list] with [checkedAt] written into the rows that were just read. */
    fun marking(courseIds: Set<String>, checkedAt: Long, list: List<PendingEnrolment>): List<PendingEnrolment> =
        list.map { if (it.courseId in courseIds) it.copy(lastCheckedAt = checkedAt) else it }
}
