// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.persistence.blubberAuthors
import de.studapp2.open.data.persistence.isOwnPrivateChat
import de.studapp2.open.data.persistence.toBlubberComment
import de.studapp2.open.data.persistence.toBlubberThread
import de.studapp2.open.data.persistence.toUserProfile
import kotlinx.serialization.json.JsonPrimitive
import java.io.IOException

/**
 * A private chat in the making, carried between attempts.
 *
 * @property threadId Set once the channel exists on the server.
 * @property invited Set once the invitations went through.
 * @property sent Set once the server took the first message.
 * @property participantIds Who takes part besides the author.
 * @property message The first message; a chat without one is never created.
 * @property creation Set before the channel is requested; its answer may get lost.
 * @property messagePosted Set before the first message is posted; its answer may get lost.
 */
data class BlubberPrivateChatDraft(
    val threadId: String? = null,
    val invited: Boolean = false,
    val sent: Boolean = false,
    val participantIds: List<String>,
    val message: String,
    val creation: BlubberChatCreation? = null,
    val messagePosted: Boolean = false,
)

/**
 * What tells the channel of an unanswered request from every other one.
 *
 * @property message The text it was requested with.
 * @property knownThreadIds Channels that existed before the first request.
 */
data class BlubberChatCreation(val message: String, val knownThreadIds: Set<String>)

/** How far an attempt to start a private chat got. */
sealed interface BlubberStartResult {
    /**
     * The chat exists and carries its first message.
     *
     * @property thread The new channel.
     */
    data class Created(val thread: BlubberThread) : BlubberStartResult

    /**
     * A step failed. The draft resumes at exactly that step.
     *
     * @property draft What already happened, to continue from.
     * @property status HTTP status of the failed step, null without an answer.
     */
    data class Incomplete(val draft: BlubberPrivateChatDraft, val status: Int?) : BlubberStartResult
}

/**
 * Starts private chats, manages their participants and follows channels.
 *
 * A private chat is three calls – create, invite, first message – and the API
 * has no way to delete a channel again. A half-finished attempt therefore must
 * never start over: the draft remembers what already happened, and a retry
 * continues where it stopped instead of leaving an empty channel behind. Where
 * only the answer was lost, the retry finds the server's channel or message
 * instead of sending it a second time.
 */
class BlubberConversationService(
    private val client: JsonApiClient,
    private val threadRepository: BlubberThreadRepository,
    private val commentRepository: BlubberCommentRepository,
) {
    /** Runs the three steps of [draft], resuming the ones that are still open. */
    suspend fun startPrivateChat(draft: BlubberPrivateChatDraft, orgId: String): BlubberStartResult {
        val attempt = Attempt(draft, orgId)
        return try {
            val thread = attempt.run()
            if (thread == null) attempt.incomplete(null) else BlubberStartResult.Created(thread)
        } catch (error: JsonApiException) {
            attempt.incomplete(error.httpStatus)
        } catch (_: IOException) {
            // Offline: keep the progress so the next attempt resumes it.
            attempt.incomplete(null)
        }
    }

    /** One attempt; [draft] always holds what is done so far, whichever step fails. */
    private inner class Attempt(private var draft: BlubberPrivateChatDraft, private val orgId: String) {
        fun incomplete(status: Int?) = BlubberStartResult.Incomplete(draft, status)

        /** Null when the channel could not be read back. */
        suspend fun run(): BlubberThread? {
            val threadId = draft.threadId ?: requestThread() ?: return null
            if (!draft.invited) {
                invite(draft.participantIds, threadId)
                draft = draft.copy(invited = true)
            }
            if (!draft.sent) sendMessage(threadId)
            return storeThread(threadId, orgId)
        }

        private suspend fun requestThread(): String? {
            val lost = draft.creation?.let { findCreated(it) }
            draft = draft.copy(creation = creationOf(draft, orgId))
            val threadId = lost ?: createThread(draft.message)
            draft = draft.copy(threadId = threadId)
            return threadId
        }

        private suspend fun sendMessage(threadId: String) {
            val lost = if (draft.messagePosted) findOwnMessage(threadId, orgId) else null
            draft = draft.copy(messagePosted = true)
            val comment = lost?.let { withText(it, draft.message) } ?: postFirstMessage(draft.message, threadId, orgId)
            draft = draft.copy(sent = true)
            if (comment != null) commentRepository.upsertAll(listOf(comment))
        }
    }

    /** Everyone taking part, by name. */
    suspend fun participants(threadId: String, orgId: String): List<UserProfile> {
        val (_, included) = client.fetchOneWithIncluded(
            path = "/blubber-threads/$threadId",
            extraParams = mapOf("include" to "mentions", "fields[users]" to "formatted-name,username"),
        )
        return included.mapNotNull { it.toUserProfile(orgId) }.sortedBy { it.fullName.lowercase() }
    }

    /** Invites more people into an existing private chat. */
    suspend fun addParticipants(userIds: List<String>, threadId: String) {
        invite(userIds, threadId)
    }

    /**
     * Leaves a private chat and drops it locally. The API only lets someone
     * remove themselves, so this is "leave", never "remove that person".
     */
    suspend fun leave(threadId: String, orgId: String, userId: String) {
        client.writeRelationship(
            method = "DELETE",
            path = "/blubber-threads/$threadId/relationships/mentions",
            type = "users",
            ids = listOf(userId),
        )
        commentRepository.deleteAllInThread(threadId, orgId)
        threadRepository.delete(threadId, orgId)
    }

    /** Turns notifications for a channel on or off and stores the result. */
    suspend fun setFollowed(followed: Boolean, threadId: String, orgId: String) {
        client.patchAttributeValues(
            path = "/blubber-threads/$threadId",
            type = "blubber-threads",
            id = threadId,
            attributes = mapOf("is-followed" to JsonPrimitive(followed)),
        )
        val stored = threadRepository.find(threadId, orgId) ?: return
        threadRepository.upsertAll(listOf(stored.copy(isFollowed = followed)))
    }

    /** The channels known before the first request stay the ones of that request. */
    private suspend fun creationOf(draft: BlubberPrivateChatDraft, orgId: String) = BlubberChatCreation(
        message = draft.message,
        knownThreadIds = draft.creation?.knownThreadIds
            ?: threadRepository.all(orgId).mapTo(mutableSetOf()) { it.id },
    )

    /** The channel an unanswered request created after all: new, untouched and with nobody else in it. */
    private suspend fun findCreated(creation: BlubberChatCreation): String? {
        val userId = ownUserId()
        val (threads, _) = client.fetchAllWithIncluded(
            path = "/users/$userId/blubber-threads",
            pageSize = PAGE_SIZE,
            extraParams = mapOf(
                "fields[blubber-threads]" to "content,context-type,author,mentions",
            ),
        )
        return threads.firstOrNull {
            it.id !in creation.knownThreadIds && it.isOwnPrivateChat(userId, creation.message) && holdsNoMessages(it.id)
        }?.id
    }

    private suspend fun holdsNoMessages(threadId: String): Boolean =
        client.fetchAllWithIncluded(path = "/blubber-threads/$threadId/comments", pageSize = PAGE_SIZE).first.isEmpty()

    /** The first message, when an unanswered request delivered it: the new channel holds no other of this user. */
    private suspend fun findOwnMessage(threadId: String, orgId: String): BlubberComment? {
        val userId = ownUserId()
        val (comments, included) = client.fetchAllWithIncluded(
            path = "/blubber-threads/$threadId/comments",
            pageSize = PAGE_SIZE,
            extraParams = BLUBBER_COMMENT_FIELDS,
        )
        val authors = blubberAuthors(included)
        return comments
            .mapNotNull { it.toBlubberComment(orgId, threadId, authors) }
            .firstOrNull { it.authorId == userId }
    }

    /** [comment] with the text as it reads now, should it have changed since the unanswered request. */
    private suspend fun withText(comment: BlubberComment, text: String): BlubberComment {
        if (comment.contentRaw.trim() == text.trim()) return comment
        val updated = client.patchForResource(
            path = "/blubber-comments/${comment.id}",
            type = "blubber-comments",
            id = comment.id,
            attributes = mapOf("content" to JsonPrimitive(text)),
        ) { it.toBlubberComment(comment.orgId, comment.threadId) }
        return updated ?: comment
    }

    private suspend fun ownUserId(): String = client.currentUserId() ?: throw IOException("user id not resolved")

    private suspend fun createThread(message: String): String? = client.postForResource(
        path = "/blubber-threads",
        payload = blubberThreadPayload(BlubberContextType.PRIVATE.wireValue, message),
    ) { resource -> resource.id }

    private suspend fun invite(userIds: List<String>, threadId: String) {
        if (userIds.isEmpty()) return
        client.writeRelationship(
            method = "POST",
            path = "/blubber-threads/$threadId/relationships/mentions",
            type = "users",
            ids = userIds,
        )
    }

    private suspend fun postFirstMessage(
        message: String,
        threadId: String,
        orgId: String,
    ): BlubberComment? = client.postForResource(
        path = "/blubber-threads/$threadId/comments",
        payload = blubberCommentPayload(message),
    ) { resource -> resource.toBlubberComment(orgId, threadId) }

    /** Null when the channel was created but could not be read back. */
    private suspend fun storeThread(threadId: String, orgId: String): BlubberThread? {
        val thread = client.fetchOne("/blubber-threads/$threadId") { it.toBlubberThread(orgId) } ?: return null
        threadRepository.upsertAll(listOf(thread))
        return thread
    }

    private companion object {
        const val PAGE_SIZE = 100
    }
}
