// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.sync

import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeltaSyncRunnerTest {

    private class FakeStore : SyncStampStore {
        val stamps = mutableMapOf<Pair<String, SyncResource>, SyncStamp>()
        var writes = 0

        override suspend fun read(orgId: String, resource: SyncResource): SyncStamp? = stamps[orgId to resource]

        override suspend fun write(orgId: String, resource: SyncResource, stamp: SyncStamp) {
            writes++
            stamps[orgId to resource] = stamp
        }
    }

    private class Recorder {
        val filters = mutableListOf<Map<String, String>>()
        val applied = mutableListOf<Boolean>()
    }

    private var now = T0
    private val store = FakeStore()
    private val runner = DeltaSyncRunner(store = store, clock = { now }, fullReconcileIntervalMillis = DAY)

    private suspend fun sync(
        recorder: Recorder = Recorder(),
        orgId: String = "org",
        resource: SyncResource = SyncResource.NEWS,
        batches: (Map<String, String>) -> SyncBatch<String> = { SyncBatch(listOf("a"), false, false) },
    ): Recorder {
        runner.run(
            orgId = orgId,
            resource = resource,
            fetch = { filter ->
                recorder.filters += filter
                // Time passes while the request is in flight.
                now += FETCH_DURATION
                batches(filter)
            },
            apply = { _, reconcile -> recorder.applied += reconcile },
        )
        return recorder
    }

    @Test
    fun `first run fetches everything, reconciles and stamps the start time`() = runTest {
        val rec = sync()

        assertEquals(listOf(emptyMap<String, String>()), rec.filters)
        assertEquals(listOf(true), rec.applied)
        assertEquals(SyncStamp(lastSuccessAt = T0, lastFullAt = T0), store.stamps["org" to SyncResource.NEWS])
    }

    @Test
    fun `next run sends the previous start time and only upserts`() = runTest {
        sync()
        val secondStart = now
        val rec = sync()

        assertEquals(listOf(mapOf("filter[updated_since]" to "2026-09-16T08:00:00Z")), rec.filters)
        assertEquals(listOf(false), rec.applied)
        assertEquals(SyncStamp(lastSuccessAt = secondStart, lastFullAt = T0), store.stamps["org" to SyncResource.NEWS])
    }

    @Test
    fun `a failed delta run upserts what it got but keeps the stamp`() = runTest {
        sync()
        val before = store.stamps.getValue("org" to SyncResource.NEWS)

        val rec = sync { SyncBatch(listOf("partial"), failed = true, deltaRejected = false) }

        assertEquals(listOf(false), rec.applied)
        assertEquals(before, store.stamps["org" to SyncResource.NEWS])
    }

    @Test
    fun `an incomplete full run neither reconciles nor stamps`() = runTest {
        val rec = sync { SyncBatch(listOf("partial"), failed = true, deltaRejected = false) }

        assertEquals(listOf(false), rec.applied)
        assertTrue(store.stamps.isEmpty())
    }

    @Test
    fun `a failing apply leaves the stamp untouched`() = runTest {
        val thrown = suspendCatching {
            runner.run<String>(
                orgId = "org",
                resource = SyncResource.NEWS,
                fetch = { SyncBatch(listOf("a"), false, false) },
                apply = { _, _ -> error("disk full") },
            )
        }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException)
        assertEquals(0, store.writes)
    }

    @Test
    fun `a rejected filter is retried as a full fetch and remembered`() = runTest {
        sync()
        val rec = sync { filter ->
            val refused = filter.isNotEmpty()
            SyncBatch(emptyList(), failed = refused, deltaRejected = refused)
        }

        assertEquals(2, rec.filters.size)
        assertEquals(emptyMap<String, String>(), rec.filters[1])
        assertEquals(listOf(true), rec.applied)
        assertTrue(store.stamps.getValue("org" to SyncResource.NEWS).deltaRejected)

        val third = sync()
        assertEquals(listOf(emptyMap<String, String>()), third.filters)
    }

    @Test
    fun `a rejection is remembered even when the retry fails`() = runTest {
        sync()
        val before = store.stamps.getValue("org" to SyncResource.NEWS)

        sync { filter -> SyncBatch(emptyList(), failed = true, deltaRejected = filter.isNotEmpty()) }

        assertEquals(before.copy(deltaRejected = true), store.stamps["org" to SyncResource.NEWS])
    }

    @Test
    fun `stamps are isolated per organization and resource`() = runTest {
        sync(orgId = "org-a", resource = SyncResource.NEWS)

        val otherOrg = sync(orgId = "org-b", resource = SyncResource.NEWS)
        val otherResource = sync(orgId = "org-a", resource = SyncResource.EVENTS)

        assertEquals(listOf(emptyMap<String, String>()), otherOrg.filters)
        assertEquals(listOf(emptyMap<String, String>()), otherResource.filters)
        assertEquals(3, store.stamps.size)
    }

    @Test
    fun `a cleared store starts over with a full fetch`() = runTest {
        sync()
        store.stamps.clear()

        val rec = sync()

        assertEquals(listOf(emptyMap<String, String>()), rec.filters)
        assertEquals(listOf(true), rec.applied)
    }

    @Test
    fun `a full reconcile is due once the interval has passed`() {
        val stamp = SyncStamp(lastSuccessAt = T0 + DAY - 1, lastFullAt = T0)

        assertEquals(T0 + DAY - 1, runner.deltaSince(stamp, now = T0 + DAY - 1, SyncResource.NEWS))
        assertNull(runner.deltaSince(stamp, now = T0 + DAY, SyncResource.NEWS))
    }

    @Test
    fun `no delta without a stamp, after a rejection or when the clock went back`() {
        assertNull(runner.deltaSince(null, now = T0, SyncResource.NEWS))
        assertNull(runner.deltaSince(SyncStamp(T0, T0, deltaRejected = true), now = T0 + 1, SyncResource.NEWS))
        assertNull(runner.deltaSince(SyncStamp(lastSuccessAt = T0, lastFullAt = null), now = T0 + 1, SyncResource.NEWS))
        assertNull(runner.deltaSince(SyncStamp(lastSuccessAt = T0, lastFullAt = T0), now = T0 - 1, SyncResource.NEWS))
    }

    @Test
    fun `a mailbox is reconciled weekly, cheap resources daily`() {
        // No override here: the periods each resource carries are the point.
        val perResource = DeltaSyncRunner(store = store, clock = { now })
        val stamp = SyncStamp(lastSuccessAt = T0, lastFullAt = T0)

        assertTrue(perResource.fullReconcileDue(stamp, now = T0 + DAY, SyncResource.NEWS))
        assertFalse(perResource.fullReconcileDue(stamp, now = T0 + DAY, SyncResource.MESSAGES))
        assertTrue(perResource.fullReconcileDue(stamp, now = T0 + 7 * DAY, SyncResource.MESSAGES))
        // A clock that jumped backwards must not postpone the complete pass.
        assertTrue(perResource.fullReconcileDue(stamp, now = T0 - 1, SyncResource.MESSAGES))
        assertTrue(perResource.fullReconcileDue(null, now = T0, SyncResource.MESSAGES))
    }

    @Test
    fun `a run that stopped early neither deletes nor counts as the complete pass`() = runTest {
        store.stamps["org" to SyncResource.NEWS] = SyncStamp(lastSuccessAt = T0, lastFullAt = T0)
        now = T0 + 2 * DAY
        val applied = mutableListOf<Boolean>()

        runner.run(
            orgId = "org",
            resource = SyncResource.NEWS,
            fetch = { SyncBatch(listOf("a"), failed = false, deltaRejected = false, stoppedEarly = true) },
            apply = { _, reconcile -> applied += reconcile },
        )

        assertEquals(listOf(false), applied, "an incomplete run must not delete")
        assertEquals(T0, store.read("org", SyncResource.NEWS)?.lastFullAt, "the complete pass stays due")
        assertEquals(now, store.read("org", SyncResource.NEWS)?.lastSuccessAt, "but the run did succeed")
    }

    @Test
    fun `without a store every run is a full fetch`() = runTest {
        val plain = DeltaSyncRunner(store = null, clock = { now })
        val filters = mutableListOf<Map<String, String>>()
        val applied = mutableListOf<Boolean>()
        repeat(2) {
            plain.run(
                orgId = "org",
                resource = SyncResource.MESSAGES,
                fetch = { filter ->
                    filters += filter
                    SyncBatch(listOf("a"), false, false)
                },
                apply = { _, reconcile -> applied += reconcile },
            )
        }

        assertTrue(filters.all { it.isEmpty() })
        assertEquals(listOf(true, true), applied)
    }

    private companion object {
        // 2026-09-16T08:00:00.250Z – sub-second part is dropped from the filter.
        const val T0 = 1_789_545_600_250L
        const val FETCH_DURATION = 5_000L
        const val DAY = 24L * 60 * 60 * 1000
    }
}
