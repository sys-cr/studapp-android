// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

/** One row of a channel timeline. */
sealed interface BlubberTimelineRow {
    /** Stable identity for list keys. */
    val key: String

    /**
     * History between two known windows is missing.
     *
     * @property range The missing period.
     */
    data class Gap(val range: BlubberRange) : BlubberTimelineRow {
        override val key: String get() = "gap-${range.from}"
    }

    /**
     * Marker before the first message the user has not seen.
     *
     * @property count How many unseen messages follow.
     */
    data class UnreadDivider(val count: Int) : BlubberTimelineRow {
        override val key: String get() = UNREAD_KEY
    }

    /**
     * A stored comment.
     *
     * @property comment The message.
     */
    data class Comment(val comment: BlubberComment) : BlubberTimelineRow {
        override val key: String get() = commentKey(comment.id)
    }

    /**
     * A message of the user that the server has not confirmed yet.
     *
     * @property item The queued message.
     */
    data class Outbox(val item: BlubberOutboxItem) : BlubberTimelineRow {
        override val key: String get() = "o-${item.id}"
    }

    companion object {
        /** Key of the unread divider; the view scrolls to it on open. */
        const val UNREAD_KEY = "unread"

        /** Key of the row showing the comment [id]. */
        fun commentKey(id: String): String = "c-$id"
    }
}

/**
 * Composes what a channel view renders: stored comments in timeline order, a
 * gap row wherever the known history has a hole, the unread divider before the
 * first unseen message by someone else, and the queued messages at the end.
 */
object BlubberTimeline {
    /**
     * Rows for [comments] in any order, the known [ranges], the pending
     * [outbox] and the local read marker [visitedAt]. [currentUserId] keeps
     * the user's own messages out of the unread count.
     */
    fun rows(
        comments: List<BlubberComment>,
        ranges: BlubberRangeSet,
        outbox: List<BlubberOutboxItem>,
        visitedAt: Long?,
        currentUserId: String,
    ): List<BlubberTimelineRow> {
        val sorted = comments.sortedByTimeline()
        val unreadCount = BlubberChannelSyncEngine.unreadCount(sorted, visitedAt, currentUserId)
        val gaps = ArrayDeque(ranges.gaps())
        val rows = mutableListOf<BlubberTimelineRow>()
        var dividerPlaced = unreadCount == 0
        for (comment in sorted) {
            while (gaps.isNotEmpty() && comment.mkdate >= gaps.first().to) {
                rows += BlubberTimelineRow.Gap(gaps.removeFirst())
            }
            if (!dividerPlaced && isUnread(comment, visitedAt, currentUserId)) {
                rows += BlubberTimelineRow.UnreadDivider(unreadCount)
                dividerPlaced = true
            }
            rows += BlubberTimelineRow.Comment(comment)
        }
        gaps.mapTo(rows) { BlubberTimelineRow.Gap(it) }
        outbox.filter { it.state !is BlubberOutboxState.Sent }
            .sortedBy { it.createdAt }
            .mapTo(rows) { BlubberTimelineRow.Outbox(it) }
        return rows
    }

    private fun isUnread(comment: BlubberComment, visitedAt: Long?, currentUserId: String): Boolean {
        if (comment.authorId == currentUserId) return false
        return visitedAt == null || comment.mkdate > visitedAt
    }
}
