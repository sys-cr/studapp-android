// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Property tests for channel paging with many messages in the same second.
 * A simulated server answers the engine's requests with the
 * Stud.IP filters (strict `before`/`since`, newest-first pages, arbitrary order
 * among equal timestamps); the client applies the effects to a local store.
 *
 * Fixed seeds, bounded rounds and steps: the tests are deterministic and fast.
 * Assumption the paging API needs: fewer messages in one second than fit on a
 * page – with a strict `before` filter nothing can page past a second that
 * alone fills a page.
 */
class BlubberPagingPropertyTest {

    @Test
    fun `loading all history loses no message at page boundaries`() {
        forEachCase { case ->
            val client = Client(case.pageLimit)
            client.run(BlubberSyncTrigger.Open, case.server)
            var steps = 0
            while (client.olderAvailable() && steps < MAX_STEPS) {
                client.run(BlubberSyncTrigger.LoadOlder, case.server)
                steps++
            }

            assertTrue(client.state.historyExhausted, "history never ends: $case")
            assertEquals(case.server.ids(), client.store.keys, "lost messages: $case")
        }
    }

    @Test
    fun `a window marked complete holds every server message of that time`() {
        forEachCase { case ->
            val client = Client(case.pageLimit)
            client.run(BlubberSyncTrigger.Open, case.server)
            client.assertNoSilentGap(case)
            repeat(case.random.nextInt(0, 4)) {
                if (client.olderAvailable()) client.run(BlubberSyncTrigger.LoadOlder, case.server)
                client.assertNoSilentGap(case)
            }
        }
    }

    @Test
    fun `filling a gap loads the whole boundary second`() {
        forEachCase { case ->
            val client = Client(case.pageLimit)
            client.run(BlubberSyncTrigger.Open, case.server)
            // Retention drops old history and reopens it as a gap …
            client.retain(keepNewest = case.random.nextInt(1, case.pageLimit + 1))
            client.assertNoSilentGap(case)
            // … which the channel then loads back page by page.
            var steps = 0
            while (client.olderAvailable() && steps < MAX_STEPS) {
                client.run(BlubberSyncTrigger.LoadOlder, case.server)
                client.assertNoSilentGap(case)
                steps++
            }
            assertEquals(case.server.ids(), client.store.keys, "lost messages: $case")
        }
    }

    @Test
    fun `refreshing an unchanged channel deletes nothing`() {
        forEachCase { case ->
            // Everything is known already (an earlier session loaded it all).
            val client = Client(case.pageLimit)
            case.server.comments.forEach { client.store[it.id] = it }
            client.state = BlubberChannelSyncState(
                ranges = BlubberRangeSet().insert(
                    BlubberRange(case.server.comments.minOf { it.mkdate }, case.server.comments.maxOf { it.mkdate }),
                ),
                historyExhausted = true,
            )
            val before = client.store.keys.toSet()

            // Every fifth poll re-reads the newest window and diffs it: a
            // message beyond the page end in the boundary second is not "gone".
            repeat(BlubberChannelSyncEngine.REFRESH_EVERY) { client.run(BlubberSyncTrigger.Poll, case.server) }

            assertEquals(before, client.store.keys, "refresh deleted messages: $case")
        }
    }

    @Test
    fun `retention keeps a second either whole or not at all`() {
        forEachCase { case ->
            val comments = case.server.comments
            val retention = BlubberChannelSyncEngine.retain(
                comments = comments,
                visitedAt = null,
                state = BlubberChannelSyncState(
                    ranges = BlubberRangeSet().insert(
                        BlubberRange(comments.minOf { it.mkdate }, comments.maxOf { it.mkdate }),
                    ),
                ),
                keepNewest = case.random.nextInt(1, comments.size + 1),
            )
            val keptSeconds = comments.filter { it.id !in retention.deletedIds }.map { it.mkdate }.toSet()
            val droppedSeconds = comments.filter { it.id in retention.deletedIds }.map { it.mkdate }.toSet()
            assertTrue(keptSeconds.intersect(droppedSeconds).isEmpty(), "second split by retention: $case")
            retention.state.ranges.ranges.forEach { range ->
                assertTrue(droppedSeconds.none { range.contains(it) }, "dropped history still marked complete: $case")
            }
        }
    }

    // ── Simulation ───────────────────────────────────────────────────────────

    private data class Case(val seed: Long, val pageLimit: Int, val server: Server) {
        val random = Random(seed * 31)

        override fun toString() = "seed=$seed limit=$pageLimit server=${server.comments.map(::label)}"
    }

    /** Runs [check] for every seed with a fresh random channel. */
    private fun forEachCase(check: (Case) -> Unit) {
        for (seed in 1L..ROUNDS) {
            val random = Random(seed)
            val pageLimit = random.nextInt(2, 7)
            val seconds = random.nextInt(1, 12)
            val comments = mutableListOf<BlubberComment>()
            var second = START
            repeat(seconds) { s ->
                // Neighbouring or one second apart; up to pageLimit - 1 messages
                // share a second (see class doc).
                second += random.nextLong(1, 3)
                repeat(random.nextInt(1, pageLimit)) { n -> comments += comment("s$s-$n", second) }
            }
            check(Case(seed, pageLimit, Server(comments, random.nextLong())))
        }
    }

    /**
     * Stud.IP's paging: strict bounds, newest first for the tail and backfill,
     * oldest first for the delta; the order among equal timestamps is whatever
     * the database returns – here a fixed shuffle per server.
     */
    private class Server(val comments: List<BlubberComment>, tieSeed: Long) {
        private val tieOrder = comments.map { it.id }
            .shuffled(Random(tieSeed))
            .withIndex()
            .associate { it.value to it.index }
        private val newestFirst = compareByDescending<BlubberComment> { it.mkdate }.thenBy { tieOrder.getValue(it.id) }

        fun ids(): Set<String> = comments.mapTo(mutableSetOf()) { it.id }

        fun answer(request: BlubberSyncRequest): List<BlubberComment> = when (request) {
            is BlubberSyncRequest.Tail -> comments.sortedWith(newestFirst).take(request.limit)
            is BlubberSyncRequest.Backfill ->
                comments.filter { it.mkdate < request.before }.sortedWith(newestFirst).take(request.limit)
            is BlubberSyncRequest.Delta ->
                comments.filter { it.mkdate > request.since }.sortedWith(newestFirst.reversed()).take(request.limit)
        }
    }

    /** The app side: sync state plus the local message store. */
    private class Client(private val pageLimit: Int) {
        var state = BlubberChannelSyncState()
        val store = linkedMapOf<String, BlubberComment>()

        fun olderAvailable(): Boolean =
            BlubberChannelSyncEngine.plan(BlubberSyncTrigger.LoadOlder, state).request != null

        fun run(trigger: BlubberSyncTrigger, server: Server) {
            val plan = BlubberChannelSyncEngine.plan(trigger, state)
            state = plan.state
            // Small pages so a handful of messages already crosses page boundaries.
            val request = when (val r = plan.request ?: return) {
                is BlubberSyncRequest.Tail -> r.copy(limit = pageLimit)
                is BlubberSyncRequest.Backfill -> r.copy(limit = pageLimit)
                is BlubberSyncRequest.Delta -> r
            }
            val response = BlubberSyncResponse(server.answer(request), request.limit(), receivedAt = START)
            val applied = BlubberChannelSyncEngine.apply(request, response, store.values.toList(), state)
            applied.effects.forEach { effect ->
                when (effect) {
                    is BlubberSyncEffect.Upsert -> effect.comments.forEach { store[it.id] = it }
                    is BlubberSyncEffect.Delete -> effect.ids.forEach { store.remove(it) }
                }
            }
            state = applied.state
        }

        fun retain(keepNewest: Int) {
            val retention = BlubberChannelSyncEngine.retain(store.values.toList(), null, state, keepNewest)
            retention.deletedIds.forEach { store.remove(it) }
            state = retention.state
        }

        /** Every server message inside a window marked complete is stored. */
        fun assertNoSilentGap(case: Case) {
            val missing = case.server.comments.filter { state.ranges.covers(it.mkdate) && it.id !in store }
            assertTrue(missing.isEmpty(), "missing ${missing.map(::label)} in ${state.ranges}: $case")
        }

        private fun BlubberSyncRequest.limit() = when (this) {
            is BlubberSyncRequest.Tail -> limit
            is BlubberSyncRequest.Backfill -> limit
            is BlubberSyncRequest.Delta -> limit
        }
    }

    private companion object {
        const val ROUNDS = 400L

        fun label(comment: BlubberComment) = "${comment.id}@${comment.mkdate}"
        const val MAX_STEPS = 200
    }
}
