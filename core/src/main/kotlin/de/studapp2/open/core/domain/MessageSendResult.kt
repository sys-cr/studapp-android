// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/** What sending a message came to. */
enum class MessageSendResult {
    /** The message is on the server. */
    Sent,

    /** It is not; sending it again is safe. */
    Failed,

    /**
     * The answer was lost, so the message may have arrived. Sent again, the
     * same message is first looked for on the server.
     */
    Unconfirmed,
}
