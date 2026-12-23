// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import de.studapp2.open.core.domain.forum.ForumDiscussion

/**
 * A cached forum thread. Key `(id, orgId)`; the index serves the list of one
 * course. Everything in it comes from the server.
 */
@Entity(
    tableName = "forum_discussions",
    primaryKeys = ["id", "orgId"],
    indices = [Index("orgId", "courseId")],
)
data class ForumDiscussionEntity(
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
    @ColumnInfo(defaultValue = "0") val isMine: Boolean = false,
    @ColumnInfo(defaultValue = "0") val isSubscribed: Boolean = false,
) {
    fun toDomain() = ForumDiscussion(
        id = id,
        orgId = orgId,
        courseId = courseId,
        title = title,
        isSticky = isSticky,
        isClosed = isClosed,
        authorId = authorId,
        authorName = authorName,
        typeName = typeName,
        postingsCount = postingsCount,
        unreadCount = unreadCount,
        recentActivity = recentActivity,
        mkdate = mkdate,
        chdate = chdate,
        isMine = isMine,
        isSubscribed = isSubscribed,
    )

    companion object {
        fun fromDomain(discussion: ForumDiscussion) = ForumDiscussionEntity(
            id = discussion.id,
            orgId = discussion.orgId,
            courseId = discussion.courseId,
            title = discussion.title,
            isSticky = discussion.isSticky,
            isClosed = discussion.isClosed,
            authorId = discussion.authorId,
            authorName = discussion.authorName,
            typeName = discussion.typeName,
            postingsCount = discussion.postingsCount,
            unreadCount = discussion.unreadCount,
            recentActivity = discussion.recentActivity,
            mkdate = discussion.mkdate,
            chdate = discussion.chdate,
            isMine = discussion.isMine,
            isSubscribed = discussion.isSubscribed,
        )
    }
}

/**
 * A cached forum posting. Key `(id, orgId)`; the index is the reading order of
 * a thread. Reactions always arrive with their posting, so they are kept on
 * its row as JSON and cannot outlive it.
 */
@Entity(
    tableName = "forum_postings",
    primaryKeys = ["id", "orgId"],
    indices = [Index("orgId", "discussionId", "mkdate")],
)
data class ForumPostingEntity(
    val id: String,
    val orgId: String,
    val discussionId: String,
    val parentId: String?,
    val bodyHtml: String,
    val bodyPlain: String,
    val isAnonymous: Boolean,
    val authorId: String?,
    val authorName: String?,
    val reactionsJson: String,
    val mkdate: Long,
    val chdate: Long,
)
