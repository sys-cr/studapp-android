// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BlubberChannelSyncPlanningTest {
    private val window = BlubberChannelSyncEngine.WINDOW_LIMIT
    private val delta = BlubberChannelSyncEngine.DELTA_LIMIT

    @Test
    fun `an unsynced channel starts with the newest window`() {
        val plan = BlubberChannelSyncEngine.plan(BlubberSyncTrigger.Open, BlubberChannelSyncState())
        assertEquals(BlubberSyncRequest.Tail(window), plan.request)
    }

    @Test
    fun `a poll asks for everything after the newest known message`() {
        val state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 100)))
        val plan = BlubberChannelSyncEngine.plan(BlubberSyncTrigger.Poll, state)
        assertEquals(BlubberSyncRequest.Delta(START + 100 - 1, delta), plan.request)
        assertEquals(1, plan.state.pollCount)
    }

    @Test
    fun `every fifth poll refreshes the newest window instead`() {
        var state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 100)))
        val requests = (1..5).map {
            val plan = BlubberChannelSyncEngine.plan(BlubberSyncTrigger.Poll, state)
            state = plan.state
            plan.request
        }
        assertEquals(List(4) { BlubberSyncRequest.Delta(START + 99, delta) }, requests.take(4))
        assertEquals(BlubberSyncRequest.Tail(window), requests.last())
    }

    @Test
    fun `a poll without any known window refreshes instead of asking for a delta`() {
        val plan = BlubberChannelSyncEngine.plan(BlubberSyncTrigger.Poll, BlubberChannelSyncState())
        assertEquals(BlubberSyncRequest.Tail(window), plan.request)
    }

    @Test
    fun `loading older history asks for the time before the oldest known message`() {
        val state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 100)))
        val plan = BlubberChannelSyncEngine.plan(BlubberSyncTrigger.LoadOlder, state)
        assertEquals(BlubberSyncRequest.Backfill(START, window), plan.request)
    }

    @Test
    fun `filling a gap asks for the time before the gap ends`() {
        val plan = BlubberChannelSyncEngine.plan(BlubberSyncTrigger.FillGap(START + 42), BlubberChannelSyncState())
        assertEquals(BlubberSyncRequest.Backfill(START + 42, window), plan.request)
    }

    @Test
    fun `loading older history does nothing once the channel start is reached`() {
        val state = BlubberChannelSyncState(
            ranges = BlubberRangeSet().insert(BlubberRange(START, START + 100)),
            historyExhausted = true,
        )
        assertNull(BlubberChannelSyncEngine.plan(BlubberSyncTrigger.LoadOlder, state).request)
    }

    @Test
    fun `without history support the channel only ever polls forward from its anchor`() {
        val state = BlubberChannelSyncState(sinceInstallAnchor = START)
        assertEquals(
            BlubberSyncRequest.Delta(START - 1, delta),
            BlubberChannelSyncEngine.plan(BlubberSyncTrigger.Open, state).request,
        )
        assertNull(BlubberChannelSyncEngine.plan(BlubberSyncTrigger.LoadOlder, state).request)
        assertNull(BlubberChannelSyncEngine.plan(BlubberSyncTrigger.FillGap(START), state).request)
    }

    @Test
    fun `a rejected sort order switches the channel to forward-only polling`() {
        val response = BlubberSyncResponse(
            comments = emptyList(),
            requestedLimit = 0,
            sortRejected = true,
            receivedAt = START + 5,
        )
        val applied = BlubberChannelSyncEngine.apply(
            request = BlubberSyncRequest.Tail(window),
            response = response,
            known = emptyList(),
            state = BlubberChannelSyncState(),
        )
        assertEquals(START + 5, applied.state.sinceInstallAnchor)
        assertEquals(true, applied.state.historyExhausted)
        assertEquals(emptyList<BlubberSyncEffect>(), applied.effects)
    }
}
