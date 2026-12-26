// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import java.util.concurrent.ConcurrentHashMap

/**
 * The messages read on this device that the server may still list as unread:
 * the mark could not be sent, or an answer fetched before it is stored after it.
 */
class MessageReadMarks {
    private val confirmedByMessage = ConcurrentHashMap<Pair<String, String>, Boolean>()

    internal fun read(id: String, orgId: String) {
        confirmedByMessage[orgId to id] = false
    }

    internal fun confirm(id: String, orgId: String) {
        confirmedByMessage.replace(orgId to id, true)
    }

    /** The messages whose mark has not reached the server. */
    internal fun unsent(orgId: String): List<String> =
        confirmedByMessage.filter { (key, confirmed) -> key.first == orgId && !confirmed }.map { it.key.second }

    /** Drops what the server knows. Call before a fetch, whose answer then tells the truth. */
    internal fun forgetConfirmed(orgId: String) {
        confirmedByMessage.entries.removeIf { (key, confirmed) -> key.first == orgId && confirmed }
    }

    internal fun isRead(id: String, orgId: String): Boolean =
        confirmedByMessage.containsKey(orgId to id)

    /** Forgets everything. Call on logout: the marks belong to the departing account. */
    fun clear() = confirmedByMessage.clear()
}
