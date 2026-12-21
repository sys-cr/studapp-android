// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

/**
 * Where a Blubber channel lives (wire value of `context-type`).
 *
 * @property wireValue Value Stud.IP sends and expects.
 */
enum class BlubberContextType(val wireValue: String) {
    PUBLIC("public"),
    PRIVATE("private"),
    COURSE("course"),
    INSTITUTE("institute"),
    ;

    companion object {
        /** Order the conversation list shows the sections in. */
        val listOrder = listOf(PUBLIC, PRIVATE, COURSE, INSTITUTE)

        /** Maps a wire value; anything unknown reads as [PUBLIC]. */
        fun fromWire(value: String?): BlubberContextType = entries.firstOrNull { it.wireValue == value } ?: PUBLIC
    }
}

/**
 * A Blubber channel: private chats, one channel per course or institute, and
 * the institution-wide public stream. Its messages are the comments
 * underneath. Key: `(id, orgId)`.
 *
 * The read marker is client-local ([localVisitedAt]): Stud.IP accepts the
 * server-side one but never reads it back, so [serverUnseenCount] only serves
 * as the first value before a channel was opened in the app.
 *
 * @property id Channel id as delivered by the JSON:API.
 * @property orgId Organization the channel was synced from (tenant isolation).
 * @property contextType Kind of channel.
 * @property contextId Course or institute id for course/institute channels.
 * @property name Display name as rendered by Stud.IP.
 * @property bodyHtml Opening post, or null for a plain channel.
 * @property isCommentable Whether the current user may write in the channel.
 * @property isWritable Whether the current user may edit the opening post.
 * @property isFollowed Whether the current user follows the channel.
 * @property latestActivity Creation time of the newest comment in epoch seconds, null when empty.
 * @property mkdate Creation time in epoch seconds.
 * @property chdate Last change time in epoch seconds.
 * @property serverUnseenCount Server-side unread count at fetch time; first value only.
 * @property localVisitedAt Newest comment time the user has seen, in epoch seconds.
 */
data class BlubberThread(
    val id: String,
    val orgId: String,
    val contextType: BlubberContextType,
    val contextId: String?,
    val name: String,
    val bodyHtml: String?,
    val isCommentable: Boolean,
    val isWritable: Boolean,
    val isFollowed: Boolean,
    val latestActivity: Long?,
    val mkdate: Long,
    val chdate: Long,
    val serverUnseenCount: Int? = null,
    val localVisitedAt: Long? = null,
) {
    companion object {
        /**
         * Id of the one institution-wide public stream; every other public
         * channel is one someone opened inside that stream.
         */
        const val GLOBAL_STREAM_ID = "global"

        /**
         * Stud.IP renders a missing date as the Unix epoch, so a channel
         * without comments reports `latest-activity` at 1970. Anything at or
         * before this bound is that rendering, not a real timestamp.
         */
        const val EPOCH_GUARD_SECONDS = 366L * 24 * 60 * 60

        /** Maps a raw `latest-activity` value, dropping Stud.IP's "no date". */
        fun latestActivityOrNull(raw: Long?): Long? = raw?.takeIf { it > EPOCH_GUARD_SECONDS }
    }
}
