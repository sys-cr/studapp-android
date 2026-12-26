// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberChatCreation
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.blubber.holdsText
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberDraftRepository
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
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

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

    /** The draft was removed meanwhile, with the Blubber tile: there is nothing to continue. */
    data object Removed : BlubberStartResult
}

/**
 * Starts private chats, manages their participants and follows channels.
 *
 * A private chat is three calls – create, invite, first message – and the API
 * has no way to delete a channel again. A half-finished attempt therefore must
 * never start over: the draft remembers what already happened, and a retry
 * continues where it stopped instead of leaving an empty channel behind. Where
 * only the answer was lost, the retry finds the server's channel or message
 * instead of sending it a second time. Every step is stored before the next
 * request goes out, so this also holds after the app was closed. The text is
 * what both are found by, so it is final once the server may hold it
 * ([BlubberPrivateChatDraft.messageFixed]).
 */
class BlubberConversationService(
    private val client: JsonApiClient,
    private val threadRepository: BlubberThreadRepository,
    private val commentRepository: BlubberCommentRepository,
    private val draftRepository: BlubberDraftRepository,
) {
    /** The private chat of [orgId] that was not finished, to continue from. */
    suspend fun unfinishedChat(orgId: String): BlubberPrivateChatDraft? = draftRepository.load(orgId)

    /** Gives up on the unfinished chat of [orgId]. */
    suspend fun discardUnfinishedChat(orgId: String) = draftRepository.save(orgId, null)

    /** Runs the three steps of [draft], resuming the ones that are still open. */
    suspend fun startPrivateChat(draft: BlubberPrivateChatDraft, orgId: String): BlubberStartResult {
        val attempt = Attempt(draft, orgId)
        return try {
            val thread = attempt.run()
            if (thread == null) attempt.unfinished(null) else BlubberStartResult.Created(thread)
        } catch (error: JsonApiException) {
            attempt.unfinished(error.httpStatus)
        } catch (_: IOException) {
            // Offline: keep the progress so the next attempt resumes it.
            attempt.unfinished(null)
        } catch (_: DraftRemovedException) {
            BlubberStartResult.Removed
        }
    }

    /** One attempt; [draft] always holds what is done so far, whichever step fails. */
    private inner class Attempt(private var draft: BlubberPrivateChatDraft, private val orgId: String) {
        suspend fun unfinished(status: Int?): BlubberStartResult =
            if (isRemoved()) BlubberStartResult.Removed else BlubberStartResult.Incomplete(draft, status)

        /** Null when the channel could not be read back. */
        suspend fun run(): BlubberThread? {
            draftRepository.save(orgId, draft)
            val threadId = draft.threadId ?: requestThread() ?: return null
            if (!draft.invited) {
                invite(draft.participants.map { it.id }, threadId)
                keep(draft.copy(invited = true))
            }
            if (!draft.sent) sendMessage(threadId)
            val thread = fetchThread(threadId, orgId) ?: return null
            stopIfRemoved()
            threadRepository.upsertAll(listOf(thread))
            draftRepository.save(orgId, null)
            return thread
        }

        /**
         * Notes a step before the next request, which the app may not outlive.
         * A draft removed meanwhile, with the Blubber tile, does not come back,
         * and the attempt ends there: it neither sends nor stores anything more.
         */
        private suspend fun keep(progress: BlubberPrivateChatDraft) {
            draft = progress
            draftRepository.update(orgId, progress)
            stopIfRemoved()
        }

        private suspend fun stopIfRemoved() {
            if (isRemoved()) throw DraftRemovedException()
        }

        private suspend fun isRemoved() = draftRepository.load(orgId) == null

        private suspend fun requestThread(): String? {
            val unanswered = draft.creation
            val threadId = when (unanswered) {
                null -> firstRequest()
                else -> findCreated(unanswered) ?: createThread(draft.message)
            }
            keep(draft.copy(threadId = threadId))
            return threadId
        }

        /** Takes the note back when the server certainly has no channel, so the text can still be changed. */
        private suspend fun firstRequest(): String? {
            keep(draft.copy(creation = creationOf(draft, orgId)))
            return try {
                createThread(draft.message)
            } catch (error: JsonApiException) {
                if (error.httpStatus in REFUSED) keep(draft.copy(creation = null))
                throw error
            } catch (error: IOException) {
                if (error.neverReachedServer()) keep(draft.copy(creation = null))
                throw error
            }
        }

        private suspend fun sendMessage(threadId: String) {
            val lost = if (draft.messagePosted) findOwnMessage(draft.message, threadId, orgId) else null
            keep(draft.copy(messagePosted = true))
            val comment = lost ?: postFirstMessage(draft.message, threadId, orgId)
            keep(draft.copy(sent = true))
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

    private suspend fun creationOf(draft: BlubberPrivateChatDraft, orgId: String) = BlubberChatCreation(
        message = draft.message,
        knownThreadIds = threadRepository.all(orgId).mapTo(mutableSetOf()) { it.id },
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

    /** The first message with [text], when an unanswered request delivered it. */
    private suspend fun findOwnMessage(text: String, threadId: String, orgId: String): BlubberComment? {
        val userId = ownUserId()
        val (comments, included) = client.fetchAllWithIncluded(
            path = "/blubber-threads/$threadId/comments",
            pageSize = PAGE_SIZE,
            extraParams = BLUBBER_COMMENT_FIELDS,
        )
        val authors = blubberAuthors(included)
        return comments
            .mapNotNull { it.toBlubberComment(orgId, threadId, authors) }
            .firstOrNull { it.authorId == userId && it.holdsText(text) }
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
    private suspend fun fetchThread(threadId: String, orgId: String): BlubberThread? =
        client.fetchOne("/blubber-threads/$threadId") { it.toBlubberThread(orgId) }

    private companion object {
        const val PAGE_SIZE = 100

        const val REQUEST_TIMEOUT = 408

        /** Statuses of a request the server turned down; a timeout (408) leaves open what it did. */
        val REFUSED = (400..499) - REQUEST_TIMEOUT
    }
}

/** Ends an attempt whose draft was removed while it ran. */
private class DraftRemovedException : Exception()

/** Whether no connection came about, so the request never went out. A timeout leaves that open. */
private fun IOException.neverReachedServer(): Boolean = this is UnknownHostException ||
    this is ConnectException ||
    this is NoRouteToHostException ||
    this is SSLHandshakeException
