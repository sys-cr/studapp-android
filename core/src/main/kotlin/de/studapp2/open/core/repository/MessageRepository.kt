// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.LecturerSendResult
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.MessageSendResult
import kotlinx.coroutines.flow.Flow

/** Read/sync contract for Stud.IP messages, mirroring the iOS MessageRepository. */
interface MessageRepository {
    /** The newest [limit] cached messages (received and sent), newest first; see [ListWindow]. */
    fun getInbox(orgId: String, limit: Int): Flow<List<Message>>

    /** The newest [limit] unread received messages, newest first, without those of hidden people. */
    fun getUnread(orgId: String, limit: Int): Flow<List<Message>>

    /** A single message by id (for the detail view) – metadata only. */
    fun getMessage(id: String, orgId: String): Flow<Message?>

    /**
     * Fetches a single message's body **live** from `/messages/{id}`. Bodies
     * are never cached (privacy: data minimisation), so the detail view pulls
     * the content on demand. Returns `null` on failure.
     */
    suspend fun fetchMessageBody(id: String): String?

    /** Count of unread inbox messages from people not hidden on this device (for tab badge / filter). */
    fun getUnreadCount(orgId: String): Flow<Int>

    /**
     * Pulls the user's inbox **and** outbox into the local cache and returns the
     * resolved current-user id (or `null` if it could not be resolved). There is
     * no server-side box filter, so received and sent messages are fetched from
     * the two separate routes (`/users/{id}/inbox` + `/users/{id}/outbox`) and
     * merged; the inbox/sent/unread split happens client-side by comparing each
     * message's sender against the returned user id. The outbox is best-effort –
     * an instance without an outbox route degrades to inbox-only. Throws when
     * the mailbox could not be read and none of it is stored.
     */
    suspend fun syncMessages(orgId: String): String?

    /** Marks a message read locally and via PATCH /messages/{id}. */
    suspend fun markRead(id: String, orgId: String)

    /** Bulk "mark all as read" : local + best-effort PATCH per unread message. */
    suspend fun markAllRead(orgId: String)

    /**
     * Sends one message to [recipientIds] (`POST /messages`). Never throws; a
     * message whose answer was lost is not sent twice, see [MessageSendResult].
     */
    suspend fun sendMessage(recipientIds: List<String>, subject: String, body: String): MessageSendResult

    /**
     * Lecturer Rundmail: collects every member of [courseId] via the paginated
     * memberships endpoint and sends one `POST /messages` to all of them.
     * Returns a [LecturerSendResult] – [LecturerSendResult.Sent] carries the
     * recipient count (0 when the course has no other members), or a
     * [LecturerSendResult.Failed] with a specific reason. Teaching-only – the
     * server enforces the permission.
     */
    suspend fun sendCourseMassMail(
        courseId: String,
        subject: String,
        body: String,
    ): LecturerSendResult
}
