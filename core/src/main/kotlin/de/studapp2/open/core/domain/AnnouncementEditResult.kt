// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/** Why editing or deleting an existing announcement failed. */
enum class AnnouncementEditError {
    /** Stud.IP refused the change for this account (HTTP 403). */
    Forbidden,

    /**
     * The announcement no longer exists on the server (HTTP 404). The local
     * copy has already been dropped when this is reported.
     */
    NotFound,

    /** Stud.IP rejected the input, e.g. an end date before the start (HTTP 400/422). */
    Rejected,

    /** No usable answer: offline, timeout, 5xx, rate limit. Worth retrying. */
    Network,
}

/** Outcome of editing or deleting an announcement. */
sealed interface AnnouncementEditResult {
    /** The server accepted the change and the local cache reflects it. */
    data object Done : AnnouncementEditResult

    /**
     * The change did not happen for [error].
     *
     * @property error Classified failure reason.
     */
    data class Failed(val error: AnnouncementEditError) : AnnouncementEditResult
}
