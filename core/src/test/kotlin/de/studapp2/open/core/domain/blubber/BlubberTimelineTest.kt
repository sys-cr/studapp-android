// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BlubberTimelineTest {
    private val ranges = BlubberRangeSet()
        .insert(BlubberRange(START, START + 10))
        .insert(BlubberRange(START + 100, START + 110))

    @Test
    fun `messages are ordered by time and then by id`() {
        val rows = BlubberTimeline.rows(
            comments = listOf(comment("b", START), comment("a", START), comment("c", START + 5)),
            ranges = BlubberRangeSet().insert(BlubberRange(START, START + 5)),
            outbox = emptyList(),
            visitedAt = START + 5,
            currentUserId = "u-me",
        )
        assertEquals(listOf("c-a", "c-b", "c-c"), rows.map { it.key })
    }

    @Test
    fun `a gap row sits between the two windows it separates`() {
        val rows = BlubberTimeline.rows(
            comments = listOf(comment("a", START), comment("b", START + 100)),
            ranges = ranges,
            outbox = emptyList(),
            visitedAt = START + 110,
            currentUserId = "u-me",
        )
        assertEquals(listOf("c-a", "gap-${START + 10}", "c-b"), rows.map { it.key })
    }

    @Test
    fun `the unread divider sits before the first unseen message`() {
        val rows = BlubberTimeline.rows(
            comments = listOf(comment("a", START), comment("b", START + 5), comment("c", START + 8)),
            ranges = BlubberRangeSet().insert(BlubberRange(START, START + 8)),
            outbox = emptyList(),
            visitedAt = START,
            currentUserId = "u-me",
        )
        assertEquals(listOf("c-a", BlubberTimelineRow.UNREAD_KEY, "c-b", "c-c"), rows.map { it.key })
        assertEquals(2, (rows[1] as BlubberTimelineRow.UnreadDivider).count)
    }

    @Test
    fun `queued messages come last and in the order they were written`() {
        val rows = BlubberTimeline.rows(
            comments = listOf(comment("a", START)),
            ranges = BlubberRangeSet().insert(BlubberRange(START, START)),
            outbox = listOf(
                outboxItem("q2", createdAt = START + 20),
                outboxItem("q1", createdAt = START + 10),
                outboxItem("done", createdAt = START + 5, state = BlubberOutboxState.Sent("42")),
            ),
            visitedAt = START,
            currentUserId = "u-me",
        )
        assertEquals(listOf("c-a", "o-q1", "o-q2"), rows.map { it.key })
    }
}
