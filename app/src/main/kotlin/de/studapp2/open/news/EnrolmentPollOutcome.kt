// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import de.studapp2.open.core.domain.PendingEnrolmentPolicy

/**
 * The second half of a background run: did one of the open enrolments come
 * through? The person signed up on the Stud.IP web page and is waiting on a
 * list or a draw; the only thing the JSON:API tells us is whether they are a
 * member by now.
 *
 * Once a day per row ([PendingEnrolmentPolicy.CHECK_INTERVAL_SECONDS]), with
 * one read of the person's own memberships covering all of them.
 *
 * Two deliberate differences to the news poll next door:
 *  - The read happens even with notifications switched off. It ends the
 *    tracking of a course the person has long been a member of; only the
 *    notification is silenced, not the housekeeping.
 *  - A failed read keeps `lastCheckedAt` where it is, so the next run covers
 *    the gap instead of waiting another day.
 */
sealed interface EnrolmentPollOutcome {
    /** No open enrolment is followed for the organisation. */
    data object NothingTracked : EnrolmentPollOutcome

    /** Every followed row was read within the last day. */
    data object NotDue : EnrolmentPollOutcome

    /** The memberships could not be read; the rows stay due. */
    data object Unavailable : EnrolmentPollOutcome

    /** The memberships were read; none of the open enrolments came through. */
    data object NothingNew : EnrolmentPollOutcome

    /** This many enrolments came through; one notification was offered. */
    data class Announced(val count: Int) : EnrolmentPollOutcome

    /** The account was signed out during the poll; nothing written. */
    data object SignedOut : EnrolmentPollOutcome
}
