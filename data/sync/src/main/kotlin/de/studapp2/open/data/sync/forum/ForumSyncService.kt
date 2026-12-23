// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.forum

import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumMarkup
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumQuote
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.jsonapi.holdingProblemNotices
import de.studapp2.open.data.jsonapi.withoutProblemNotices
import de.studapp2.open.data.persistence.ForumIncluded
import de.studapp2.open.data.persistence.forumTopicId
import de.studapp2.open.data.persistence.forumTypeNames
import de.studapp2.open.data.persistence.toForumDiscussion
import de.studapp2.open.data.persistence.toForumPosting
import de.studapp2.open.data.persistence.toForumReaction
import de.studapp2.open.data.persistence.toForumSubscription
import de.studapp2.open.data.persistence.userDisplayName
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** What a read of the forum came to. */
enum class ForumSyncResult {
    /** The store holds what the server has. */
    Synced,

    /**
     * `403`: the person may not read this forum through the API. Stock
     * Stud.IP answers so for every course that is not public. What was stored
     * of the course is gone.
     */
    Denied,

    /**
     * `404`: Stud.IP before 6.1 has no such route, or the course or thread is
     * gone. What was stored of it is gone too.
     */
    Missing,

    /** No usable answer; the store is unchanged. */
    Failed,
}

/** What sending a reply came to. */
enum class ForumReplyResult {
    /** The posting is on the server. */
    Sent,

    /** It is not; sending it again is safe. */
    Failed,

    /**
     * An earlier reply without an answer did arrive after all. The text given
     * now was not sent.
     */
    EarlierArrived,

    /**
     * The connection broke before the answer, and the server could not be
     * asked. The next reply asks first, so nothing is posted twice.
     */
    Unconfirmed,
}

/**
 * Reads the forum of a course into the local store and writes replies and
 * reactions. One instance serves one screen: it remembers the reply whose fate
 * is open.
 *
 * Authors are asked for with the postings only. The thread list would name who
 * started a thread even when the opening posting is anonymous (and fails with
 * a `500` when asked for that person), so the opener comes from the opening
 * posting once it was read.
 */
class ForumSyncService(
    private val client: JsonApiClient,
    private val discussions: ForumDiscussionRepository,
    private val postings: ForumPostingRepository,
) {
    private val courseLocks = ConcurrentHashMap<String, Mutex>()
    private var openReply: OpenReply? = null

    /** The signed-in person's id, or null while the server cannot be asked. */
    suspend fun currentUserId(): String? = client.currentUserId()

    /** Replaces the stored threads of [courseId]. */
    suspend fun syncDiscussions(courseId: String, orgId: String): ForumSyncResult =
        syncThreads(courseId, orgId, withMarks = false)

    /**
     * Replaces the stored threads of [courseId] and notes in which of them the
     * person wrote and which they subscribed to. A mark the server does not
     * tell right now stays as it was.
     */
    suspend fun syncMarkedDiscussions(courseId: String, orgId: String): ForumSyncResult =
        syncThreads(courseId, orgId, withMarks = true)

    private suspend fun syncThreads(courseId: String, orgId: String, withMarks: Boolean): ForumSyncResult = read(
        courseId = courseId,
        orgId = orgId,
        onMissing = { discussions.deleteCourse(courseId, orgId) },
    ) {
        val (resources, included) = fetchAll(
            "/courses/$courseId/forum-discussions",
            mapOf("include" to "discussion-type"),
        )
        val typeNames = forumTypeNames(included)
        val known = discussions.ofCourse(courseId, orgId).associateBy { it.id }
        // An empty forum has nothing to mark, so it costs one request.
        val marks = if (withMarks && resources.isNotEmpty()) fetchMarks(courseId, resources) else Marks()
        discussions.reconcile(
            resources.mapNotNull { resource ->
                resource.toForumDiscussion(orgId, courseId, typeNames, known[resource.id])?.let(marks::applyTo)
            },
            courseId,
            orgId,
        )
    }

    private suspend fun fetchMarks(courseId: String, threads: List<JsonApiResourceObject>): Marks {
        val userId = currentUserId()
        val mine = userId?.let {
            optional { fetchAll("/courses/$courseId/forum-discussions", mapOf("filter[user-ids]" to it)).first }
        }
        val subscriptions = optional {
            fetchAll("/courses/$courseId/forum-subscriptions", mapOf("include" to "subject")).first
        }
        val switched = subscriptions?.mapNotNull { it.toForumSubscription() }?.toMap()
        return Marks(
            mine = mine?.mapTo(mutableSetOf()) { it.id },
            // A subscription to the thread itself outweighs the one to its topic.
            subscribed = switched?.let { on ->
                threads.filter { on[it.id] ?: on[it.forumTopicId()] ?: false }.mapTo(mutableSetOf()) { it.id }
            },
        )
    }

    /** The answer to a request the list can do without; a failure is not worth a notice. */
    private suspend fun <T> optional(request: suspend () -> T): T? = withoutProblemNotices {
        try {
            request()
        } catch (_: JsonApiException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    /** Replaces the stored postings of a thread. The server marks them read. */
    suspend fun syncPostings(discussionId: String, courseId: String, orgId: String): ForumSyncResult =
        read(courseId, orgId, onMissing = { postings.deleteDiscussion(discussionId, orgId) }) {
            val (resources, included) = fetchAll(
                "/forum-discussions/$discussionId/postings",
                mapOf("include" to "author,reactions"),
            )
            val userId = currentUserId()
            val resolved = ForumIncluded.of(included)
            val fresh = resources.mapNotNull { it.toForumPosting(orgId, discussionId, userId, resolved) }
            postings.reconcile(fresh, discussionId, orgId)
            noteOpener(fresh, discussionId, orgId)
        }

    /** Notes who started the thread. An anonymous opening posting names nobody, not even to its author. */
    private suspend fun noteOpener(fresh: List<ForumPosting>, discussionId: String, orgId: String) {
        val opening = fresh.minByOrNull { it.mkdate }?.takeUnless { it.isAnonymous }
        discussions.setAuthor(opening?.authorId, opening?.authorName, discussionId, orgId)
    }

    /**
     * Posts [text], quoting [quote] if there is one. A success is a success
     * even when nothing can be read afterwards: the posting is stored from the
     * answer itself.
     */
    suspend fun reply(
        text: String,
        quote: ForumQuote?,
        discussionId: String,
        courseId: String,
        orgId: String,
    ): ForumReplyResult = holdingProblemNotices({ it != ForumReplyResult.Sent }) {
        val content = ForumMarkup.reply(text, quote)
        val earlier = openReply
        val settled = when {
            content.isEmpty() -> ForumReplyResult.Failed
            earlier != null -> settle(earlier, content, discussionId, courseId, orgId)
            else -> null
        }
        if (settled != null) return@holdingProblemNotices settled
        val attempt = OpenReply(
            content = content,
            knownIds = postings.ofDiscussion(discussionId, orgId).mapTo(mutableSetOf()) { it.id },
        )
        openReply = attempt
        val arrived = post(attempt, quote?.postingId, discussionId, orgId)
        if (arrived == null) return@holdingProblemNotices fateOf(attempt, discussionId, courseId, orgId)
        openReply = null
        if (arrived) ForumReplyResult.Sent else ForumReplyResult.Failed
    }

    /** What became of the reply still open; null when it never arrived and [content] may go out. */
    private suspend fun settle(
        earlier: OpenReply,
        content: String,
        discussionId: String,
        courseId: String,
        orgId: String,
    ): ForumReplyResult? = when (fateOf(earlier, discussionId, courseId, orgId)) {
        ForumReplyResult.Failed -> null
        ForumReplyResult.Unconfirmed -> ForumReplyResult.Unconfirmed
        else -> if (earlier.content == content) ForumReplyResult.Sent else ForumReplyResult.EarlierArrived
    }

    /** Whether the server took the reply; null when its answer does not say. */
    private suspend fun post(attempt: OpenReply, parentId: String?, discussionId: String, orgId: String): Boolean? =
        try {
            val created = client.postForResource(
                path = "/forum-postings",
                payload = replyPayload(discussionId, parentId, attempt.content),
            ) { it.toForumPosting(orgId, discussionId, currentUserId = null) }
            if (created != null) storeOwn(created)
            true
        } catch (error: JsonApiException) {
            if (error.httpStatus >= SERVER_ERROR) null else false
        } catch (_: IOException) {
            null
        }

    /**
     * Places [emoji] on [posting], or takes the person's own one back. Returns
     * false when the server refused or could not be reached; doing it twice is
     * harmless, since the server keeps one reaction per person and emoji.
     */
    suspend fun toggleReaction(posting: ForumPosting, emoji: String): Boolean {
        val own = posting.reactionOf(currentUserId(), emoji)
        return try {
            if (own != null) {
                removeReaction(own.id)
                updateStored(posting) { it.copy(reactions = it.reactions.filterNot { placed -> placed.id == own.id }) }
            } else {
                val placed = client.postForResource("/forum-posting-reactions", reactionPayload(posting.id, emoji)) {
                    it.toForumReaction()
                }
                if (placed != null) {
                    updateStored(posting) {
                        it.copy(reactions = it.reactions.filterNot { old -> old.id == placed.id } + placed)
                    }
                }
            }
            true
        } catch (_: JsonApiException) {
            false
        } catch (_: IOException) {
            false
        }
    }

    /** A reaction taken back elsewhere already is what the person wanted. */
    private suspend fun removeReaction(id: String) {
        val failure = suspendCatching { client.delete("/forum-posting-reactions/$id") }.exceptionOrNull() ?: return
        if ((failure as? JsonApiException)?.httpStatus != NOT_FOUND) throw failure
    }

    /** One read of a course at a time, so a slow older answer cannot overwrite a newer one. */
    private suspend fun read(
        courseId: String,
        orgId: String,
        onMissing: suspend () -> Unit,
        block: suspend () -> Unit,
    ): ForumSyncResult = courseLocks.getOrPut(courseId) { Mutex() }.withLock {
        try {
            block()
            ForumSyncResult.Synced
        } catch (error: JsonApiException) {
            when (error.httpStatus) {
                FORBIDDEN -> {
                    discussions.deleteCourse(courseId, orgId)
                    ForumSyncResult.Denied
                }
                NOT_FOUND -> {
                    onMissing()
                    ForumSyncResult.Missing
                }
                else -> ForumSyncResult.Failed
            }
        } catch (_: IOException) {
            ForumSyncResult.Failed
        }
    }

    private suspend fun fetchAll(path: String, parameters: Map<String, String>) =
        client.withNegotiatedPageSize { pageSize -> client.fetchAllWithIncluded(path, pageSize, parameters) }

    /** Whether the reply without an answer arrived: a new own posting that says the same. */
    private suspend fun fateOf(
        attempt: OpenReply,
        discussionId: String,
        courseId: String,
        orgId: String,
    ): ForumReplyResult {
        val userId = currentUserId() ?: return ForumReplyResult.Unconfirmed
        if (syncPostings(discussionId, courseId, orgId) != ForumSyncResult.Synced) return ForumReplyResult.Unconfirmed
        val arrived = postings.ofDiscussion(discussionId, orgId).any {
            it.authorId == userId &&
                it.id !in attempt.knownIds &&
                ForumMarkup.saysTheSame(it.bodyHtml, attempt.content)
        }
        if (!arrived) return ForumReplyResult.Failed
        openReply = null
        return ForumReplyResult.Sent
    }

    /** The answer to a post names its author by id only; the name is the person's own. */
    private suspend fun storeOwn(created: ForumPosting) {
        val user = client.currentUser()
        postings.upsertAll(
            listOf(
                created.copy(
                    authorId = created.authorId ?: user?.id,
                    authorName = user?.userDisplayName().takeIf { !created.isAnonymous },
                ),
            ),
        )
    }

    private suspend fun updateStored(posting: ForumPosting, change: (ForumPosting) -> ForumPosting) {
        val stored = postings.ofDiscussion(posting.discussionId, posting.orgId).firstOrNull { it.id == posting.id }
        if (stored != null) postings.upsertAll(listOf(change(stored)))
    }

    /** Thread ids by what the person has to do with them; null where the server did not tell. */
    private class Marks(private val mine: Set<String>? = null, private val subscribed: Set<String>? = null) {
        fun applyTo(thread: ForumDiscussion): ForumDiscussion = thread.copy(
            isMine = mine?.contains(thread.id) ?: thread.isMine,
            isSubscribed = subscribed?.contains(thread.id) ?: thread.isSubscribed,
        )
    }

    /** A reply whose answer never came, with the postings known before it was sent. */
    private class OpenReply(val content: String, val knownIds: Set<String>)

    private companion object {
        const val FORBIDDEN = 403
        const val NOT_FOUND = 404
        const val SERVER_ERROR = 500
    }
}
