// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

/**
 * One message inside a Blubber channel. Key: `(id, orgId)`.
 *
 * Stored with a bounded retention (see [BlubberChannelSyncEngine.retain]); the
 * body is kept as delivered and rendered through the app's allow-list renderer,
 * never through a WebView.
 *
 * @property id Comment id as delivered by the JSON:API.
 * @property orgId Organization the comment was synced from (tenant isolation).
 * @property threadId Channel the comment belongs to.
 * @property authorId Author user id, null for an external contact.
 * @property authorName Author display name resolved from the included authors.
 * @property bodyHtml Body as rendered by Stud.IP, without its wrapper element.
 * @property bodyPlain Plain-text fallback for previews, screen readers and the duplicate check.
 * @property contentRaw Raw Stud.IP markup, kept only to pre-fill the editor.
 * @property isWritable Whether the current user may edit or delete the comment.
 * @property mkdate Creation time in epoch seconds – the timeline key.
 * @property chdate Last edit time in epoch seconds; equals [mkdate] when never edited.
 * @property authorAvatarUrl Author avatar URL from the included authors, if any.
 */
data class BlubberComment(
    val id: String,
    val orgId: String,
    val threadId: String,
    val authorId: String?,
    val authorName: String?,
    val bodyHtml: String,
    val bodyPlain: String,
    val contentRaw: String,
    val isWritable: Boolean,
    val mkdate: Long,
    val chdate: Long,
    val authorAvatarUrl: String? = null,
)

/**
 * Timeline order `(mkdate, id)`. Stud.IP sorts by creation time alone, which
 * has second resolution, so the id breaks ties and a reload never reshuffles
 * the list.
 */
fun List<BlubberComment>.sortedByTimeline(): List<BlubberComment> = sortedWith(compareBy({ it.mkdate }, { it.id }))

/** Whether this is a message with [text], as typed or as rendered; the server may change the white space. */
fun BlubberComment.holdsText(text: String): Boolean {
    val needle = normaliseSpaces(text)
    return normaliseSpaces(contentRaw) == needle || normaliseSpaces(bodyPlain) == needle
}

internal fun normaliseSpaces(text: String): String =
    text.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
