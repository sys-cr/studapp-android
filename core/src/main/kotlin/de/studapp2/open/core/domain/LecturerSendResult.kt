// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * Why a lecturer announcement or mass-mail send failed. Mirrors the iOS
 * `LecturerCommunicationError` cases so the composer can show a specific
 * reason instead of a single generic error line.
 */
enum class LecturerSendError {
    /** The account is not (or no longer) a lecturer of the course (HTTP 403). */
    NotALecturer,

    /** The server is rate-limiting sends (HTTP 429). */
    RateLimited,

    /**
     * The answer was lost, so the text may have arrived. Sent again, the same
     * text is first looked for on the server.
     */
    Unconfirmed,

    /** Transport failure or any other unclassified error. */
    Network,
}

/** Outcome of a lecturer announcement or mass-mail send. */
sealed interface LecturerSendResult {
    /**
     * Delivered. [recipientCount] is null when the endpoint reports no count.
     *
     * @property recipientCount Number of recipients reached, if reported.
     */
    data class Sent(val recipientCount: Int?) : LecturerSendResult

    /**
     * The send failed for [error].
     *
     * @property error Classified failure reason.
     */
    data class Failed(val error: LecturerSendError) : LecturerSendResult
}
