// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberThread

/**
 * A cached chat channel. Key `(id, orgId)`; the two indices serve the
 * conversation list (newest activity first) and the lookup of a course's
 * channel from the course detail.
 *
 * [localVisitedAt] and [syncStateJson] are client-only columns: the server
 * neither sends nor stores them, and a refresh must not overwrite them.
 */
@Entity(
    tableName = "blubber_threads",
    primaryKeys = ["id", "orgId"],
    indices = [Index("orgId", "latestActivity"), Index("orgId", "contextType", "contextId")],
)
data class BlubberThreadEntity(
    val id: String,
    val orgId: String,
    val contextType: String,
    val contextId: String?,
    val name: String,
    val bodyHtml: String?,
    val isCommentable: Boolean,
    val isWritable: Boolean,
    val isFollowed: Boolean,
    val latestActivity: Long?,
    val mkdate: Long,
    val chdate: Long,
    val serverUnseenCount: Int?,
    val localVisitedAt: Long?,
    val syncStateJson: String?,
) {
    fun toDomain() = BlubberThread(
        id = id,
        orgId = orgId,
        contextType = BlubberContextType.fromWire(contextType),
        contextId = contextId,
        name = name,
        bodyHtml = bodyHtml,
        isCommentable = isCommentable,
        isWritable = isWritable,
        isFollowed = isFollowed,
        latestActivity = latestActivity,
        mkdate = mkdate,
        chdate = chdate,
        serverUnseenCount = serverUnseenCount,
        localVisitedAt = localVisitedAt,
    )

    companion object {
        fun fromDomain(thread: BlubberThread) = BlubberThreadEntity(
            id = thread.id,
            orgId = thread.orgId,
            contextType = thread.contextType.wireValue,
            contextId = thread.contextId,
            name = thread.name,
            bodyHtml = thread.bodyHtml,
            isCommentable = thread.isCommentable,
            isWritable = thread.isWritable,
            isFollowed = thread.isFollowed,
            latestActivity = thread.latestActivity,
            mkdate = thread.mkdate,
            chdate = thread.chdate,
            serverUnseenCount = thread.serverUnseenCount,
            localVisitedAt = thread.localVisitedAt,
            syncStateJson = null,
        )
    }
}

/**
 * One cached message. Key `(id, orgId)`; the index is the timeline key, so a
 * window read never scans a channel with a five-digit message count.
 */
@Entity(
    tableName = "blubber_comments",
    primaryKeys = ["id", "orgId"],
    indices = [Index("orgId", "threadId", "mkdate")],
)
data class BlubberCommentEntity(
    val id: String,
    val orgId: String,
    val threadId: String,
    val authorId: String?,
    val authorName: String?,
    val authorAvatarUrl: String?,
    val bodyHtml: String,
    val bodyPlain: String,
    val contentRaw: String,
    val isWritable: Boolean,
    val mkdate: Long,
    val chdate: Long,
) {
    fun toDomain() = BlubberComment(
        id = id,
        orgId = orgId,
        threadId = threadId,
        authorId = authorId,
        authorName = authorName,
        bodyHtml = bodyHtml,
        bodyPlain = bodyPlain,
        contentRaw = contentRaw,
        isWritable = isWritable,
        mkdate = mkdate,
        chdate = chdate,
        authorAvatarUrl = authorAvatarUrl,
    )

    companion object {
        fun fromDomain(comment: BlubberComment) = BlubberCommentEntity(
            id = comment.id,
            orgId = comment.orgId,
            threadId = comment.threadId,
            authorId = comment.authorId,
            authorName = comment.authorName,
            authorAvatarUrl = comment.authorAvatarUrl,
            bodyHtml = comment.bodyHtml,
            bodyPlain = comment.bodyPlain,
            contentRaw = comment.contentRaw,
            isWritable = comment.isWritable,
            mkdate = comment.mkdate,
            chdate = comment.chdate,
        )
    }
}

/**
 * A message the user sent that the server has not confirmed yet. Key
 * `(id, orgId)`. The delivery state is stored as JSON because it carries a
 * payload (next attempt, rejection status, server id) that would otherwise
 * need three more columns.
 */
@Entity(
    tableName = "blubber_outbox",
    primaryKeys = ["id", "orgId"],
    indices = [Index("orgId", "createdAt")],
)
data class BlubberOutboxEntity(
    val id: String,
    val orgId: String,
    val threadId: String,
    val authorId: String,
    val content: String,
    val createdAt: Long,
    val attempt: Int,
    val stateJson: String,
    /** Comment ids the duplicate check must skip, comma-separated (ids carry no commas). */
    @ColumnInfo(defaultValue = "")
    val knownCommentIds: String = "",
)
