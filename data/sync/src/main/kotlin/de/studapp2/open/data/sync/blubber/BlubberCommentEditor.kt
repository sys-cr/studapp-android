// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.blubber

import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.JsonApiClient
import kotlinx.serialization.json.JsonPrimitive

/**
 * Edits and deletes the user's own messages. The local row changes first so
 * the timeline reacts at once; if the server refuses, the previous row comes
 * back and the caller is told.
 */
class BlubberCommentEditor(
    private val client: JsonApiClient,
    private val commentRepository: BlubberCommentRepository,
    private val now: () -> Long = { System.currentTimeMillis() / MILLIS_PER_SECOND },
) {
    /** Replaces the text of [comment]; false when the server refused. */
    suspend fun edit(comment: BlubberComment, content: String): Boolean {
        commentRepository.upsertAll(listOf(applying(content, comment, now())))
        val sent = suspendCatching {
            client.patchAttributeValues(
                path = "/blubber-comments/${comment.id}",
                type = "blubber-comments",
                id = comment.id,
                attributes = mapOf("content" to JsonPrimitive(content)),
            )
        }
        if (sent.isFailure) commentRepository.upsertAll(listOf(comment))
        return sent.isSuccess
    }

    /** Removes [comment]; false when the server refused and the message reappears. */
    suspend fun delete(comment: BlubberComment): Boolean {
        commentRepository.delete(setOf(comment.id), comment.orgId)
        val sent = suspendCatching { client.delete("/blubber-comments/${comment.id}") }
        if (sent.isFailure) commentRepository.upsertAll(listOf(comment))
        return sent.isSuccess
    }

    /**
     * The message with its new text. The body is shown as plain text until the
     * next window refresh brings the server's own rendering back.
     */
    private fun applying(content: String, comment: BlubberComment, at: Long): BlubberComment = comment.copy(
        bodyHtml = escape(content),
        bodyPlain = content,
        contentRaw = content,
        chdate = at,
    )

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
