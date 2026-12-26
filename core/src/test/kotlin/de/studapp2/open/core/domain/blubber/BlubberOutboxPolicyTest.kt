// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlubberOutboxPolicyTest {
    @Test
    fun `the wait doubles per attempt and stops at the cap`() {
        assertEquals(2.0, BlubberOutboxPolicy.delaySeconds(1))
        assertEquals(4.0, BlubberOutboxPolicy.delaySeconds(2))
        assertEquals(8.0, BlubberOutboxPolicy.delaySeconds(3))
        assertEquals(BlubberOutboxPolicy.MAX_DELAY_SECONDS, BlubberOutboxPolicy.delaySeconds(20))
    }

    @Test
    fun `jitter spreads the wait by at most a fifth`() {
        val base = BlubberOutboxPolicy.delaySeconds(3)
        assertEquals(base * 0.8, BlubberOutboxPolicy.delaySeconds(3, jitter = 0.0), TOLERANCE)
        assertEquals(base * 1.2, BlubberOutboxPolicy.delaySeconds(3, jitter = 1.0), TOLERANCE)
        assertEquals(base, BlubberOutboxPolicy.delaySeconds(3, jitter = 0.5), TOLERANCE)
    }

    @Test
    fun `offline and overload are worth another attempt`() {
        assertTrue(BlubberOutboxPolicy.isRetryable(null))
        assertTrue(BlubberOutboxPolicy.isRetryable(0))
        assertTrue(BlubberOutboxPolicy.isRetryable(429))
        assertTrue(BlubberOutboxPolicy.isRetryable(503))
    }

    @Test
    fun `a plain rejection is final`() {
        assertFalse(BlubberOutboxPolicy.isRetryable(400))
        assertFalse(BlubberOutboxPolicy.isRetryable(403))
        assertFalse(BlubberOutboxPolicy.isRetryable(404))
    }

    @Test
    fun `a retryable failure reschedules the message`() {
        val next = BlubberOutboxPolicy.afterFailure(outboxItem("1"), status = 503, now = START, jitter = 0.5)
        assertEquals(1, next.attempt)
        assertEquals(BlubberOutboxState.Pending(START + 2), next.state)
    }

    @Test
    fun `a final rejection parks the message with its status`() {
        val next = BlubberOutboxPolicy.afterFailure(outboxItem("1"), status = 422, now = START, jitter = 0.5)
        assertEquals(BlubberOutboxState.Failed(422), next.state)
        assertEquals(0, next.attempt)
    }

    @Test
    fun `one message per channel is in flight at a time`() {
        val items = listOf(
            outboxItem("a", createdAt = START, state = BlubberOutboxState.Sending),
            outboxItem("b", createdAt = START + 1),
            outboxItem("c", createdAt = START + 2, threadId = "t2"),
        )
        assertEquals("c", BlubberOutboxPolicy.nextToSend(items, now = START + 10)?.id)
    }

    @Test
    fun `a message waiting for its retry holds back the later ones of its channel only`() {
        val items = listOf(
            outboxItem("a", createdAt = START, state = BlubberOutboxState.Pending(START + 100)),
            outboxItem("b", createdAt = START + 1),
            outboxItem("c", createdAt = START + 2, threadId = "t2"),
        )
        assertEquals("c", BlubberOutboxPolicy.nextToSend(items, now = START + 10)?.id)
        assertNull(BlubberOutboxPolicy.nextToSend(items.take(2), now = START + 10))
        assertEquals("a", BlubberOutboxPolicy.nextToSend(items, now = START + 100)?.id)
    }

    @Test
    fun `a rejected message holds nothing back`() {
        val items = listOf(
            outboxItem("a", createdAt = START, state = BlubberOutboxState.Failed(422)),
            outboxItem("b", createdAt = START + 1),
        )
        assertEquals("b", BlubberOutboxPolicy.nextToSend(items, now = START + 10)?.id)
    }

    @Test
    fun `the oldest due message goes first`() {
        val items = listOf(outboxItem("late", createdAt = START + 100), outboxItem("early", createdAt = START))
        assertEquals("early", BlubberOutboxPolicy.nextToSend(items, now = START + 200)?.id)
    }

    @Test
    fun `failed and delivered messages are never picked up again`() {
        val items = listOf(
            outboxItem("a", state = BlubberOutboxState.Failed(422)),
            outboxItem("b", state = BlubberOutboxState.Sent("42")),
        )
        assertNull(BlubberOutboxPolicy.nextToSend(items, now = START + 1_000))
    }

    @Test
    fun `a message is not due before its next attempt time`() {
        val items = listOf(outboxItem("a", state = BlubberOutboxState.Pending(START + 100)))
        assertNull(BlubberOutboxPolicy.nextToSend(items, now = START))
        assertNotNull(BlubberOutboxPolicy.nextToSend(items, now = START + 100))
    }

    @Test
    fun `the same text sent after the attempt began counts as a duplicate`() {
        val item = outboxItem("a", createdAt = START, content = "  hello   world ")
        val stored = listOf(comment("s1", START + 5, authorId = "u-me", text = "hello world"))
        assertEquals("s1", BlubberOutboxPolicy.duplicateOf(item, stored)?.id)
    }

    @Test
    fun `an older message with the same text is not a duplicate`() {
        val item = outboxItem("a", createdAt = START, content = "hello")
        val stored = listOf(comment("s1", START - 3_600, authorId = "u-me", text = "hello"))
        assertNull(BlubberOutboxPolicy.duplicateOf(item, stored))
    }

    @Test
    fun `the same text by someone else is not a duplicate`() {
        val item = outboxItem("a", createdAt = START, content = "hello")
        val stored = listOf(comment("s1", START + 5, authorId = "u-other", text = "hello"))
        assertNull(BlubberOutboxPolicy.duplicateOf(item, stored))
    }

    @Test
    fun `an identical message known when queueing is never taken for the new one`() {
        val earlier = comment("s1", START - 10, authorId = "u-me", text = "ok")
        val fresh = outboxItem("a", createdAt = START, content = "ok")
        val item = fresh.copy(knownCommentIds = BlubberOutboxPolicy.knownAtEnqueue(fresh, listOf(earlier)))

        assertEquals(setOf("s1"), item.knownCommentIds)
        assertNull(BlubberOutboxPolicy.duplicateOf(item, listOf(earlier)))
        val own = comment("s2", START + 2, authorId = "u-me", text = "ok")
        assertEquals("s2", BlubberOutboxPolicy.duplicateOf(item, listOf(earlier, own))?.id)
    }

    @Test
    fun `an identical message is remembered whatever the device clock says`() {
        val earlier = comment("s1", START - 3_600, authorId = "u-me", text = "ok")
        val fresh = outboxItem("a", createdAt = START, content = "ok")

        assertEquals(setOf("s1"), BlubberOutboxPolicy.knownAtEnqueue(fresh, listOf(earlier)))
    }

    @Test
    fun `a delivered copy is claimed for later identical queued messages only`() {
        val first = outboxItem("a", createdAt = START, content = "ok")
        val second = outboxItem("b", createdAt = START + 1, content = " ok ")
        val other = outboxItem("c", createdAt = START + 2, content = "something else")

        val claimed = BlubberOutboxPolicy.claim(first, "s1", listOf(first, second, other))

        assertEquals(listOf("b"), claimed.map { it.id })
        assertEquals(setOf("s1"), claimed.single().knownCommentIds)
    }

    private companion object {
        /** Comparing seconds computed through powers of two needs a little slack. */
        const val TOLERANCE = 1e-9
    }
}
