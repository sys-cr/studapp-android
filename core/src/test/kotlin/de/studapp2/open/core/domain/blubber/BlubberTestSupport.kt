// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

/** Fixed point in time the fixtures below are anchored to (epoch seconds). */
internal const val START = 1_750_000_000L

/** A comment with sensible defaults; only what a test cares about is passed. */
internal fun comment(
    id: String,
    mkdate: Long,
    authorId: String? = "u-other",
    text: String = "message $id",
    threadId: String = "t1",
): BlubberComment = BlubberComment(
    id = id,
    orgId = "org",
    threadId = threadId,
    authorId = authorId,
    authorName = "Author",
    bodyHtml = text,
    bodyPlain = text,
    contentRaw = text,
    isWritable = authorId == "u-me",
    mkdate = mkdate,
    chdate = mkdate,
)

/** A queued message with sensible defaults. */
internal fun outboxItem(
    id: String,
    createdAt: Long = START,
    threadId: String = "t1",
    content: String = "hello",
    state: BlubberOutboxState = BlubberOutboxState.Pending(createdAt),
): BlubberOutboxItem = BlubberOutboxItem(
    id = id,
    orgId = "org",
    threadId = threadId,
    authorId = "u-me",
    content = content,
    createdAt = createdAt,
    state = state,
)
