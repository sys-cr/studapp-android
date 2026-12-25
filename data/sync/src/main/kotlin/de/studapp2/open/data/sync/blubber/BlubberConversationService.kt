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
 */
data class BlubberPrivateChatDraft(
    val threadId: String? = null,
    val invited: Boolean = false,
    val sent: Boolean = false,
    val participantIds: List<String>,
    val message: String,
)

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
 * continues where it stopped instead of leaving an empty channel behind.
 */
class BlubberConversationService(
    private val client: JsonApiClient,
    private val threadRepository: BlubberThreadRepository,
    private val commentRepository: BlubberCommentRepository,
) {
    /** Runs the three steps of [draft], resuming the ones that are still open. */
    suspend fun startPrivateChat(draft: BlubberPrivateChatDraft, orgId: String): BlubberStartResult {
        var progress = draft
        return try {
            if (progress.threadId == null) {
                progress = progress.copy(threadId = createThread(progress.message))
            }
            val threadId = progress.threadId ?: return BlubberStartResult.Incomplete(progress, null)
            if (!progress.invited) {
                invite(progress.participantIds, threadId)
                progress = progress.copy(invited = true)
            }
            if (!progress.sent) {
                val comment = postFirstMessage(progress.message, threadId, orgId)
                progress = progress.copy(sent = true)
                if (comment != null) commentRepository.upsertAll(listOf(comment))
            }
            val thread = storeThread(threadId, orgId)
                ?: return BlubberStartResult.Incomplete(progress, null)
            BlubberStartResult.Created(thread)
        } catch (error: JsonApiException) {
            BlubberStartResult.Incomplete(progress, error.httpStatus)
        } catch (_: IOException) {
            // Offline: keep the progress so the next attempt resumes it.
            BlubberStartResult.Incomplete(progress, null)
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
}
