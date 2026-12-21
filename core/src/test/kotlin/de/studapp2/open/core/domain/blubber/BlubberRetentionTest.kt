// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlubberRetentionTest {
    private val comments = (1..10).map { comment("c$it", START + it * 10) }

    @Test
    fun `the newest messages and everything unread are kept`() {
        val retention = BlubberChannelSyncEngine.retain(
            comments = comments,
            visitedAt = START + 40,
            state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 100))),
            keepNewest = 2,
        )
        assertEquals(setOf("c1", "c2", "c3", "c4"), retention.deletedIds)
        assertEquals(START + 50, retention.state.ranges.oldest)
        assertTrue(retention.state.ranges.ranges.isNotEmpty())
    }

    @Test
    fun `nothing is dropped below the retention limit`() {
        val retention = BlubberChannelSyncEngine.retain(
            comments = comments,
            visitedAt = null,
            state = BlubberChannelSyncState(),
            keepNewest = 50,
        )
        assertEquals(emptySet<String>(), retention.deletedIds)
    }

    @Test
    fun `dropping history reopens it as a gap`() {
        val retention = BlubberChannelSyncEngine.retain(
            comments = comments,
            visitedAt = null,
            state = BlubberChannelSyncState(historyExhausted = true),
            keepNewest = 1,
        )
        assertEquals(false, retention.state.historyExhausted)
    }

    @Test
    fun `only messages by other people count as unread`() {
        val mixed = listOf(
            comment("a", START + 10, authorId = "u-me"),
            comment("b", START + 20, authorId = "u-other"),
            comment("c", START + 30, authorId = "u-other"),
        )
        assertEquals(2, BlubberChannelSyncEngine.unreadCount(mixed, visitedAt = START, currentUserId = "u-me"))
    }

    @Test
    fun `messages at or before the read marker are not unread`() {
        val mixed = listOf(comment("a", START + 10), comment("b", START + 20))
        assertEquals(1, BlubberChannelSyncEngine.unreadCount(mixed, visitedAt = START + 10, currentUserId = "u-me"))
    }
}
