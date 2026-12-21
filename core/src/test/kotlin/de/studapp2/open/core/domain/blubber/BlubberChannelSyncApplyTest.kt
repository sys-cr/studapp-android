// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlubberChannelSyncApplyTest {
    private val limit = 3

    private fun response(comments: List<BlubberComment>, requestedLimit: Int = limit) = BlubberSyncResponse(
        comments = comments,
        requestedLimit = requestedLimit,
        receivedAt = START + 1_000,
    )

    @Test
    fun `a full page leaves the window open towards older history`() {
        val comments = listOf(comment("a", START), comment("b", START + 10), comment("c", START + 20))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(comments),
            known = emptyList(),
            state = BlubberChannelSyncState(),
        )
        assertFalse(applied.state.historyExhausted)
        // The oldest second may hold more messages beyond the page end, so it is
        // not part of the complete window.
        assertEquals(BlubberRange(START + 1, START + 20), applied.state.ranges.ranges.single())
        assertEquals(listOf(BlubberSyncEffect.Upsert(comments)), applied.effects)
    }

    @Test
    fun `a refresh keeps messages in the boundary second that fell off the page`() {
        // Three messages share the oldest second; the full page carries one.
        val known = listOf(comment("a", START), comment("b", START), comment("c", START + 10))
        val server = listOf(comment("b", START), comment("c", START + 10), comment("d", START + 20))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(server),
            known = known,
            state = BlubberChannelSyncState(),
        )
        assertEquals(listOf(BlubberSyncEffect.Upsert(server)), applied.effects)
    }

    @Test
    fun `a full backfill page leaves its oldest second open`() {
        val state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START + 100, START + 200)))
        val older = listOf(comment("x", START + 50), comment("y", START + 60), comment("z", START + 70))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Backfill(START + 100, limit),
            response(older),
            known = emptyList(),
            state = state,
        )
        assertEquals(BlubberRange(START + 51, START + 200), applied.state.ranges.ranges.single())
        // The next page asks for the boundary second again.
        assertEquals(
            BlubberSyncRequest.Backfill(START + 51, BlubberChannelSyncEngine.WINDOW_LIMIT),
            BlubberChannelSyncEngine.plan(BlubberSyncTrigger.LoadOlder, applied.state).request,
        )
    }

    @Test
    fun `a page filled by one second is taken whole so paging moves on`() {
        val sameSecond = listOf(comment("a", START), comment("b", START), comment("c", START))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(sameSecond),
            known = emptyList(),
            state = BlubberChannelSyncState(),
        )
        assertEquals(BlubberRange(START, START), applied.state.ranges.ranges.single())
    }

    @Test
    fun `a short page means the channel start is reached`() {
        val comments = listOf(comment("a", START), comment("b", START + 10))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(comments),
            known = emptyList(),
            state = BlubberChannelSyncState(),
        )
        assertTrue(applied.state.historyExhausted)
    }

    @Test
    fun `an empty channel drops everything that was stored`() {
        val known = listOf(comment("a", START), comment("b", START + 10))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(emptyList()),
            known = known,
            state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 10))),
        )
        assertEquals(listOf(BlubberSyncEffect.Delete(setOf("a", "b"))), applied.effects)
        assertTrue(applied.state.ranges.isEmpty)
    }

    @Test
    fun `a refresh deletes what is missing inside the returned window`() {
        val known = listOf(comment("a", START), comment("b", START + 10), comment("c", START + 20))
        val server = listOf(comment("a", START), comment("c", START + 20))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(server),
            known = known,
            state = BlubberChannelSyncState(),
        )
        assertEquals(BlubberSyncEffect.Delete(setOf("b")), applied.effects.last())
    }

    @Test
    fun `a refresh keeps what is stored outside the returned window`() {
        val known = listOf(comment("old", START), comment("a", START + 100), comment("b", START + 110))
        val server = listOf(comment("a", START + 100), comment("b", START + 110), comment("c", START + 120))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(server),
            known = known,
            state = BlubberChannelSyncState(),
        )
        assertEquals(listOf(BlubberSyncEffect.Upsert(server)), applied.effects)
    }

    @Test
    fun `an edited message replaces the stored one`() {
        val edited = comment("a", START, text = "changed").copy(chdate = START + 60)
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Tail(limit),
            response(listOf(edited)),
            known = listOf(comment("a", START)),
            state = BlubberChannelSyncState(),
        )
        assertEquals(listOf(BlubberSyncEffect.Upsert(listOf(edited))), applied.effects)
    }

    @Test
    fun `a delta drops what is already stored`() {
        val known = listOf(comment("a", START))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Delta(START - 1, limit),
            response(listOf(comment("a", START), comment("b", START + 10))),
            known = known,
            state = BlubberChannelSyncState(),
        )
        assertEquals(listOf(BlubberSyncEffect.Upsert(listOf(comment("b", START + 10)))), applied.effects)
    }

    @Test
    fun `an empty delta changes nothing`() {
        val state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 10)))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Delta(START + 9, limit),
            response(emptyList()),
            known = emptyList(),
            state = state,
        )
        assertEquals(emptyList<BlubberSyncEffect>(), applied.effects)
        assertEquals(state, applied.state)
    }

    @Test
    fun `a delta never deletes even when the server returns less than is stored`() {
        val known = listOf(comment("a", START), comment("b", START + 10))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Delta(START - 1, limit),
            response(listOf(comment("a", START))),
            known = known,
            state = BlubberChannelSyncState(),
        )
        assertTrue(applied.effects.none { it is BlubberSyncEffect.Delete })
    }

    @Test
    fun `a backfill merges with the window it was loaded for`() {
        val state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START + 100, START + 200)))
        val older = listOf(comment("x", START + 50), comment("y", START + 60))
        val applied = BlubberChannelSyncEngine.apply(
            BlubberSyncRequest.Backfill(START + 100, limit),
            response(older),
            known = emptyList(),
            state = state,
        )
        assertEquals(BlubberRange(START + 50, START + 200), applied.state.ranges.ranges.single())
        assertTrue(applied.state.historyExhausted)
    }
}
