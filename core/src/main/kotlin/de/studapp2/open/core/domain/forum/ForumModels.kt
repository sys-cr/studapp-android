// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.forum

import kotlinx.serialization.Serializable

/**
 * One thread of a course's forum. Key `(id, orgId)`.
 *
 * The counts and the activity stamp come from the server, which also keeps the
 * read position: reading the postings marks them read there.
 *
 * @property authorId Who started the thread, known once its opening posting was
 *   read, and null when that one is anonymous. The server's own answer to "who"
 *   is never kept: it names the person even then.
 * @property authorName The name to [authorId].
 * @property typeName Name of the discussion type (e.g. "Fragen"), if it has one.
 * @property recentActivity Epoch seconds of the newest posting, null without one.
 * @property isMine The signed-in person wrote in it, also anonymously. Known
 *   once the overview of all forums was read.
 * @property isSubscribed The person subscribed to it or to its topic. Known like [isMine].
 */
data class ForumDiscussion(
    val id: String,
    val orgId: String,
    val courseId: String,
    val title: String,
    val isSticky: Boolean,
    val isClosed: Boolean,
    val authorId: String?,
    val authorName: String?,
    val typeName: String?,
    val postingsCount: Int,
    val unreadCount: Int,
    val recentActivity: Long?,
    val mkdate: Long,
    val chdate: Long,
    val isMine: Boolean = false,
    val isSubscribed: Boolean = false,
) {
    /** What the list sorts by and shows: the last activity, else the last change. */
    val activityAt: Long get() = recentActivity ?: chdate
}

/**
 * One posting of a thread. Key `(id, orgId)`.
 *
 * @property parentId The posting this one answers, if any.
 * @property bodyHtml Unwrapped server HTML; only the allow-list rich text renders it.
 * @property authorId Null for someone else's anonymous posting. The person's own
 *   anonymous posting keeps it, so it can be told apart from the others.
 * @property authorName Always null for an anonymous posting.
 */
data class ForumPosting(
    val id: String,
    val orgId: String,
    val discussionId: String,
    val parentId: String?,
    val bodyHtml: String,
    val bodyPlain: String,
    val isAnonymous: Boolean,
    val authorId: String?,
    val authorName: String?,
    val reactions: List<ForumReaction>,
    val mkdate: Long,
    val chdate: Long,
) {
    /**
     * The author as anyone may read it: [anonymous] for an anonymous posting,
     * [unknown] where the server names nobody.
     */
    fun shownAuthor(anonymous: String, unknown: String): String =
        if (isAnonymous) anonymous else authorName?.takeIf { it.isNotBlank() } ?: unknown

    /**
     * The reactions as one entry per emoji, in the order they first appeared.
     * Reactions of [hiddenAuthorIds] do not count.
     */
    fun reactionTallies(currentUserId: String?, hiddenAuthorIds: Set<String> = emptySet()): List<ForumReactionTally> =
        reactions.filter { it.userId == null || it.userId !in hiddenAuthorIds }
            .groupBy { it.emoji }
            .map { (emoji, placed) ->
                ForumReactionTally(
                    emoji = emoji,
                    count = placed.size,
                    isMine = currentUserId != null && placed.any { it.userId == currentUserId },
                )
            }

    /** The reaction [userId] placed with [emoji], needed to take it back. */
    fun reactionOf(userId: String?, emoji: String): ForumReaction? =
        userId?.let { id -> reactions.firstOrNull { it.userId == id && it.emoji == emoji } }
}

/** One emoji one person placed on a posting; [id] is needed to remove it. */
@Serializable
data class ForumReaction(val id: String, val emoji: String, val userId: String? = null)

/** An emoji of the reaction bar: how many placed it, and whether the reader did. */
data class ForumReactionTally(val emoji: String, val count: Int, val isMine: Boolean)

/** The emojis a forum offers. */
object ForumReactions {
    /** The default set of Stud.IP, in the server's order. */
    val defaultEmojis: List<String> = listOf("👍", "👎", "🚀", "😀", "😎", "😕", "♥", "🎉")
}
