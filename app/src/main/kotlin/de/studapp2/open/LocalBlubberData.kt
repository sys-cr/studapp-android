// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberDraftRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository

/** Everything the app keeps of the chats on this device; it goes when the user removes the Blubber tile. */
class LocalBlubberData(
    private val outbox: BlubberOutboxRepository,
    private val drafts: BlubberDraftRepository,
    private val comments: BlubberCommentRepository,
    private val threads: BlubberThreadRepository,
) {
    /** Deletes it for [orgId], unsent texts first. */
    suspend fun delete(orgId: String) {
        outbox.deleteAll(orgId)
        drafts.save(orgId, null)
        comments.deleteAll(orgId)
        threads.deleteAll(orgId)
    }
}
