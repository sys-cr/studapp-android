// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.forum

import java.util.concurrent.ConcurrentHashMap

/** A reply whose answer never came, with the postings known before it was sent. */
internal class OpenReply(val content: String, val knownIds: Set<String>)

/**
 * The replies whose fate is open, one per thread. They outlive the screen of
 * the thread, so a reply sent again after coming back is looked for first.
 */
class OpenForumReplies {
    private val replies = ConcurrentHashMap<Pair<String, String>, OpenReply>()

    internal fun of(discussionId: String, orgId: String): OpenReply? = replies[orgId to discussionId]

    internal fun remember(reply: OpenReply, discussionId: String, orgId: String) {
        replies[orgId to discussionId] = reply
    }

    internal fun settle(discussionId: String, orgId: String) {
        replies.remove(orgId to discussionId)
    }

    /** Forgets everything. Call on logout: the texts belong to the departing account. */
    fun clear() = replies.clear()
}
