// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.LecturerSendError
import de.studapp2.open.core.domain.LecturerSendResult
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.MessageSendResult
import de.studapp2.open.core.domain.forum.ForumMarkup
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.persistence.dao.MessageDao
import de.studapp2.open.data.persistence.entity.MessageEntity
import de.studapp2.open.data.persistence.epochSeconds
import de.studapp2.open.data.persistence.jsonStr
import de.studapp2.open.data.persistence.membershipUserId
import de.studapp2.open.data.persistence.relIds
import de.studapp2.open.data.persistence.sync.BranchOutcome
import de.studapp2.open.data.persistence.sync.DeltaSyncRunner
import de.studapp2.open.data.persistence.sync.SyncBatch
import de.studapp2.open.data.persistence.sync.SyncResource
import de.studapp2.open.data.persistence.toMessageEntity
import de.studapp2.open.data.persistence.userDisplayName
import de.studapp2.open.data.persistence.value
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.contentOrNull
import java.io.IOException

class MessageRepositoryImpl(
    private val dao: MessageDao,
    private val jsonApiClient: JsonApiClient,
    private val deltaSync: DeltaSyncRunner = DeltaSyncRunner(store = null),
    private val readMarks: MessageReadMarks = MessageReadMarks(),
) : MessageRepository {

    override fun getInbox(orgId: String, limit: Int): Flow<List<Message>> {
        val rows = dao.getInbox(orgId, limit)
        return rows.map { it.map(MessageEntity::toDomain) }
    }

    override fun getUnread(orgId: String, limit: Int): Flow<List<Message>> {
        val rows = dao.getUnread(orgId, limit)
        return rows.map { it.map(MessageEntity::toDomain) }
    }

    override fun getMessage(id: String, orgId: String): Flow<Message?> = dao.getById(id, orgId).map { it?.toDomain() }

    override suspend fun fetchMessageBody(id: String): String? = suspendCatching {
        jsonApiClient.fetchOne("/messages/$id") { res ->
            (res.attributes?.value("message") ?: res.attributes?.value("body"))?.contentOrNull
        }
    }.getOrNull()

    override fun getUnreadCount(orgId: String): Flow<Int> = dao.getUnreadCount(orgId)

    override suspend fun syncMessages(orgId: String): String? {
        // Messages live under the real user id; "me" 404s on sub-routes.
        val userId = jsonApiClient.currentUserId() ?: return null
        sendReadMarks(orgId)
        readMarks.forgetConfirmed(orgId)
        // Stud.IP refuses `filter[updated_since]` on the mailbox routes, so a
        // refresh would otherwise page the whole mailbox every single time. In
        // between the periodic complete pass the run may stop at the first page
        // that holds nothing new; the ids it already has say which page that is.
        val known = if (deltaSync.mayStopEarly(orgId, SyncResource.MESSAGES)) {
            dao.getAllIds(orgId).toSet()
        } else {
            emptySet()
        }
        val complete = deltaSync.run(
            orgId = orgId,
            resource = SyncResource.MESSAGES,
            fetch = { filter -> fetchBoxes(userId, orgId, filter, known) },
            apply = { fetched, reconcile ->
                val items = fetched.map { if (readMarks.isRead(it.id, orgId)) it.copy(isRead = true) else it }
                if (reconcile) dao.reconcile(orgId, items) else dao.insertAll(items)
            },
        )
        if (!complete && dao.getAllIds(orgId).isEmpty()) throw IOException("mailbox not read")
        return userId
    }

    private suspend fun fetchBoxes(
        userId: String,
        orgId: String,
        filter: Map<String, String>,
        knownIds: Set<String>,
    ): SyncBatch<MessageEntity> {
        val outcome = BranchOutcome()
        // There is no server-side box filter: received and sent messages come
        // from two separate routes. An instance without the outbox route (403/404)
        // degrades to inbox-only instead of failing the sync.
        val inboxStop = FamiliarPageDetector(knownIds)
        val inbox = outcome.pull {
            fetchBranch("/users/$userId/inbox", orgId, forceRead = false, filter = filter, stopAt = inboxStop)
        }
        // Sent messages have no unread semantics for the sender, so they are
        // stored as read – this keeps the unread count, the badge and the
        // mark-all-read path tied to genuinely unread RECEIVED messages. The
        // inbox/sent/unread split itself keys on sender identity, not this flag.
        val outboxStop = FamiliarPageDetector(knownIds)
        val outbox = outcome.pull {
            fetchBranch("/users/$userId/outbox", orgId, forceRead = true, filter = filter, stopAt = outboxStop)
        }
        if (inboxStop.stopped || outboxStop.stopped) outcome.markStoppedEarly()
        // De-dup by message id (a message can surface in both branches, e.g. a
        // multi-recipient post the user sent to themselves). Keep first seen.
        return outcome.batch((inbox + outbox).associateBy { it.id }.values.toList())
    }

    /**
     * Pulls one message branch (inbox or outbox) and maps it to entities,
     * resolving each sender's display name from the compound document's
     * `included` users. Failures propagate to the caller's [BranchOutcome].
     *
     * The sender arrives as a `sender` relationship, so its display name only
     * comes back via `?include=sender` in the compound document – without it the
     * list and message detail would show no sender at all.
     */
    private suspend fun fetchBranch(
        path: String,
        orgId: String,
        forceRead: Boolean,
        filter: Map<String, String>,
        stopAt: FamiliarPageDetector,
    ): List<MessageEntity> {
        val (messages, included) = jsonApiClient.withNegotiatedPageSize(MAILBOX_PAGE_SIZE_CEILING) { size ->
            jsonApiClient.fetchAllWithIncluded(
                path,
                pageSize = size,
                extraParams = filter + ("include" to "sender"),
                stopAfterPage = stopAt::sawNothingNew,
            )
        }
        val nameById = included.filter { it.type == "users" }
            .associate { it.id to it.userDisplayName() }
        return messages.mapNotNull { res ->
            res.toMessageEntity(orgId)?.let { e ->
                val named = if (e.senderName == null) e.copy(senderName = nameById[e.senderId]) else e
                if (forceRead) named.copy(isRead = true) else named
            }
        }
    }

    override suspend fun markRead(id: String, orgId: String) {
        readMarks.read(id, orgId)
        dao.markRead(id, orgId)
        sendReadMarks(orgId)
    }

    override suspend fun markAllRead(orgId: String) {
        val unread = dao.getUnreadIds(orgId)
        unread.forEach { readMarks.read(it, orgId) }
        dao.markAllRead(orgId)
        sendReadMarks(orgId)
    }

    /** Tells the server what was read here; what it does not take waits for the next sync. */
    private suspend fun sendReadMarks(orgId: String) {
        for (id in readMarks.unsent(orgId)) {
            val sent = suspendCatching { patchRead(id) }.onSuccess { readMarks.confirm(id, orgId) }
            // Without a connection the others would only wait for theirs to fail.
            if (sent.exceptionOrNull() is IOException) return
        }
    }

    private suspend fun patchRead(id: String) {
        jsonApiClient.patchAttributes(
            "/messages/$id",
            type = "messages",
            id = id,
            attributes = mapOf("is-read" to true),
        )
    }

    // Result boundary: whatever goes wrong becomes a typed result for the UI.
    override suspend fun sendMessage(recipientIds: List<String>, subject: String, body: String): MessageSendResult =
        suspendCatching {
            val recipients = recipientIds.filterTo(mutableSetOf()) { it.isNotBlank() }
            when {
                recipients.isEmpty() -> MessageSendResult.Failed
                deliver(OutgoingMessage(recipients, subject, body)) -> MessageSendResult.Sent
                else -> MessageSendResult.Unconfirmed
            }
        }.getOrDefault(MessageSendResult.Failed)

    // Result boundary: every failure becomes a typed LecturerSendResult for the UI.
    override suspend fun sendCourseMassMail(
        courseId: String,
        subject: String,
        body: String,
    ): LecturerSendResult = suspendCatching {
        // Collect every member's user id (paginated, deduped) – a user can
        // legally appear under more than one permission in a course.
        val recipients = sortedSetOf<String>()
        jsonApiClient.paginate("/courses/$courseId/memberships") { res -> res.membershipUserId() }
            .collect { page -> recipients.addAll(page.filterNotNull()) }
        when {
            recipients.isEmpty() -> LecturerSendResult.Sent(0)
            deliver(OutgoingMessage(recipients, subject, body)) -> LecturerSendResult.Sent(recipients.size)
            else -> LecturerSendResult.Failed(LecturerSendError.Unconfirmed)
        }
    }.getOrElse { LecturerSendResult.Failed(it.toLecturerSendError()) }

    private data class OutgoingMessage(val recipients: Set<String>, val subject: String, val body: String)

    private val sends = UnansweredSends<OutgoingMessage>(jsonApiClient::serverTime)

    /** True once [message] is on the server, false while nobody knows. */
    private suspend fun deliver(message: OutgoingMessage): Boolean = sends.send(
        text = message,
        hasArrived = { since -> isInOutbox(message, since) },
        post = { post(message) },
    )

    private suspend fun post(message: OutgoingMessage) {
        val recipientData = message.recipients.joinToString(",") { """{"type":"users","id":${jsonApiEscape(it)}}""" }
        val subject = jsonApiEscape(message.subject)
        val payload = """
            {"data":{"type":"messages",
            "attributes":{"subject":$subject,"message":${jsonApiEscape(message.body)}},
            "relationships":{"recipients":{"data":[$recipientData]}}}}
        """.trimIndent().replace("\n", "")
        jsonApiClient.postJson("/messages", payload)
    }

    /** Looks through the newest sent messages; the outbox runs newest first. */
    private suspend fun isInOutbox(message: OutgoingMessage, since: Long): Boolean {
        val userId = jsonApiClient.currentUserId() ?: throw IOException("user id not resolved")
        val (sent, _) = jsonApiClient.fetchPageWithIncluded("/users/$userId/outbox", OUTBOX_LOOKUP_SIZE)
        return sent.any { it.isSameAs(message) && (it.mkdateSeconds() ?: 0L) >= since }
    }

    /** Stud.IP adds the people a recipient forwards their messages to. */
    private fun JsonApiResourceObject.isSameAs(message: OutgoingMessage): Boolean =
        jsonStr(attributes?.get("subject"))?.trim() == message.subject.trim() &&
            ForumMarkup.saysTheSame(jsonStr(attributes?.get("message")).orEmpty(), message.body) &&
            relIds("recipients")?.containsAll(message.recipients) != false
}

/** How many sent messages are searched for one whose answer was lost. */
private const val OUTBOX_LOOKUP_SIZE = 10

/**
 * A mailbox page carries the full message body, so it is far heavier than a
 * page of file references. Some instances answer 200 messages with a 500 after some
 * 15 seconds and leaves the inbox empty, while serving 200 file-refs from the
 * same instance without complaint – hence a ceiling for this route only,
 * instead of lowering the size for every service.
 */
private const val MAILBOX_PAGE_SIZE_CEILING = 30

/**
 * Recognises the page at which a mailbox walk may stop: one that holds nothing
 * the cache does not already have means the server has nothing newer behind it.
 *
 * Only a newest-first route may end this way. On an ascending one the first page
 * is the oldest mail and stopping there would miss every new message, so the
 * first page's own order decides. One instance per branch walk – the two
 * mailboxes are separate routes and answer independently.
 */
private class FamiliarPageDetector(private val knownIds: Set<String>) {
    private var newestFirst: Boolean? = null

    /** True once a page ended the walk; read after the walk to report it. */
    var stopped: Boolean = false
        private set

    fun sawNothingNew(page: List<JsonApiResourceObject>): Boolean {
        if (knownIds.isEmpty() || page.isEmpty()) return false
        if (newestFirst == null) newestFirst = page.isDescendingByCreation()
        stopped = newestFirst == true && page.none { it.id !in knownIds }
        return stopped
    }
}

/**
 * Whether a page runs newest first, read off its own first and last row. A
 * single-row page counts as descending, which is harmless: with one row the
 * question of order does not arise.
 */
private fun List<JsonApiResourceObject>.isDescendingByCreation(): Boolean {
    val first = firstOrNull()?.mkdateSeconds() ?: return false
    val last = lastOrNull()?.mkdateSeconds() ?: return false
    return first >= last
}

private fun JsonApiResourceObject.mkdateSeconds(): Long? = attributes?.value("mkdate")?.let(::epochSeconds)
