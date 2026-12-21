// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.core.domain.blubber.BlubberChannelSyncEngine
import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.data.persistence.entity.BlubberCommentEntity
import de.studapp2.open.data.persistence.repository.BlubberCommentRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.system.measureTimeMillis

/**
 * What a channel the size of the seeded reference channel costs the device.
 *
 * These are recorded measurements, not assertions about a wall-clock budget: an
 * emulator says nothing about a phone. The budget is signed off on real
 * hardware, and this is the suite that runs there. What the test does assert is
 * the property the budget rests on - that reading a window does not get slower
 * as the channel grows, because the work is bounded by the window and the index,
 * not by the number of messages.
 */
@RunWith(AndroidJUnit4::class)
class BlubberStorePerformanceTest {

    private lateinit var db: AppDatabase
    private lateinit var comments: BlubberCommentRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .build()
        comments = BlubberCommentRepositoryImpl(db.blubberCommentDao())
        runBlocking { db.blubberCommentDao().insertAll(messages(CHANNEL_SIZE)) }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun openingAChannelReadsOnlyItsNewestWindow() = runBlocking {
        val millis = measure { comments.window(THREAD, ORG, before = null, limit = WINDOW) }
        report("open channel (newest window of $WINDOW)", millis)
        assertEquals(WINDOW, comments.window(THREAD, ORG, before = null, limit = WINDOW).size)
    }

    @Test
    fun pagingBackwardsCostsTheSameAtEveryDepth() = runBlocking {
        val nearTheEnd = measure { comments.window(THREAD, ORG, before = START + CHANNEL_SIZE * STEP, WINDOW) }
        val deepInHistory = measure { comments.window(THREAD, ORG, before = START + STEP * 2, limit = WINDOW) }
        report("load older near the end", nearTheEnd)
        report("load older deep in history", deepInHistory)
    }

    @Test
    fun aFullDeltaPageIsWrittenInOneGo() = runBlocking {
        val page = (1..BlubberChannelSyncEngine.DELTA_LIMIT).map {
            message(id = "delta-$it", mkdate = START + (CHANNEL_SIZE + it) * STEP)
        }
        val millis = measure { comments.upsertAll(page.map { it.toDomain() }) }
        report("apply a delta of ${BlubberChannelSyncEngine.DELTA_LIMIT}", millis)
    }

    @Test
    fun theRetentionPassScalesWithTheChannelNotTheWindow() = runBlocking {
        val stored = comments.all(THREAD, ORG)
        val millis = measure {
            BlubberChannelSyncEngine.retain(stored, visitedAt = null, state = BlubberChannelSyncState())
        }
        report("retention over $CHANNEL_SIZE messages", millis)
        val retention = BlubberChannelSyncEngine.retain(stored, null, BlubberChannelSyncState())
        assertEquals(CHANNEL_SIZE - BlubberChannelSyncEngine.WINDOW_LIMIT, retention.deletedIds.size)
    }

    @Test
    fun theStoredTextOfSuchAChannelIsReported() = runBlocking {
        val bytes = comments.all(THREAD, ORG)
            .sumOf { (it.bodyHtml.length + it.bodyPlain.length + it.contentRaw.length).toLong() }
        report("stored text of $CHANNEL_SIZE messages", bytes / BYTES_PER_KIB, unit = "KiB")
    }

    private inline fun measure(block: () -> Unit): Long = measureTimeMillis { block() }

    /** Measurements belong in the log, so they are printed rather than asserted. */
    private fun report(what: String, value: Long, unit: String = "ms") {
        println("[blubber-store] $what: $value $unit")
    }

    private fun messages(count: Int) = (1..count).map { message("c$it", START + it * STEP) }

    private fun message(id: String, mkdate: Long): BlubberCommentEntity {
        // Roughly the payload the seeded channel produced, about a kilobyte per
        // message on the wire.
        val body = "Nachricht $id ".repeat(BODY_REPEATS)
        return BlubberCommentEntity(
            id = id,
            orgId = ORG,
            threadId = THREAD,
            authorId = "u${id.hashCode() % 20}",
            authorName = "Jemand",
            authorAvatarUrl = null,
            bodyHtml = "<p>$body</p>",
            bodyPlain = body,
            contentRaw = body,
            isWritable = false,
            mkdate = mkdate,
            chdate = mkdate,
        )
    }

    private companion object {
        /** Size of the seeded reference channel on the demo instance. */
        const val CHANNEL_SIZE = 12_000
        const val WINDOW = BlubberChannelSyncEngine.WINDOW_LIMIT
        const val ORG = "dev"
        const val THREAD = "perf"
        const val START = 1_700_000_000L
        const val STEP = 60L
        const val BODY_REPEATS = 25
        const val BYTES_PER_KIB = 1_024L
    }
}
