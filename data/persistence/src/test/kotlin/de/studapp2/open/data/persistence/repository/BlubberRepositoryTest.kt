// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import androidx.room.Room
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.data.persistence.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The chat stores against a real (Robolectric) SQLite. */
@RunWith(RobolectricTestRunner::class)
class BlubberRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var threads: BlubberThreadRepositoryImpl
    private lateinit var comments: BlubberCommentRepositoryImpl
    private lateinit var outbox: BlubberOutboxRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        threads = BlubberThreadRepositoryImpl(db.blubberThreadDao())
        comments = BlubberCommentRepositoryImpl(db.blubberCommentDao())
        outbox = BlubberOutboxRepositoryImpl(db.blubberOutboxDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun aVanishedChannelTakesItsMessagesAndNobodyElses() = runBlocking {
        seed("t1", ORG)
        seed("t2", ORG)
        seed("t1", OTHER_ORG)

        threads.reconcileAll(listOf(thread("t2", ORG)), ORG)

        assertEquals(0, comments.count("t1", ORG))
        assertEquals(listOf("t2"), outbox.all(ORG).map { it.threadId })
        assertEquals(1, comments.count("t2", ORG))
        assertEquals(1, comments.count("t1", OTHER_ORG))
        assertEquals(1, outbox.all(OTHER_ORG).size)
    }

    @Test
    fun anEmptyListOrLeavingAChannelTakesItsMessagesToo() = runBlocking {
        seed("t1", ORG)
        seed("t2", ORG)

        threads.delete("t1", ORG)
        assertEquals(listOf("t2"), outbox.all(ORG).map { it.threadId })
        assertEquals(0, comments.count("t1", ORG))

        threads.reconcileAll(emptyList(), ORG)
        assertEquals(emptyList<BlubberOutboxItem>(), outbox.all(ORG))
        assertEquals(0, comments.count("t2", ORG))
        assertEquals(emptyList<BlubberThread>(), threads.all(ORG))
    }

    @Test
    fun anUpdateChangesAQueuedMessageButBringsNoDiscardedOneBack() = runBlocking {
        seed("t1", ORG)
        val queued = outbox.all(ORG).single()

        assertTrue(outbox.update(queued.copy(state = BlubberOutboxState.Sending)))
        assertEquals(BlubberOutboxState.Sending, outbox.all(ORG).single().state)

        outbox.remove(queued.id, ORG)
        assertFalse(outbox.update(queued))
        assertEquals(emptyList<BlubberOutboxItem>(), outbox.all(ORG))
    }

    private suspend fun seed(id: String, orgId: String) {
        threads.upsertAll(listOf(thread(id, orgId)))
        comments.upsertAll(listOf(comment("c-$id", id, orgId)))
        outbox.save(
            BlubberOutboxItem(
                id = "o-$id",
                orgId = orgId,
                threadId = id,
                authorId = "u1",
                content = "Hallo",
                createdAt = 1,
                state = BlubberOutboxState.Pending(1),
            ),
        )
    }

    private fun comment(id: String, threadId: String, orgId: String) = BlubberComment(
        id = id,
        orgId = orgId,
        threadId = threadId,
        authorId = "u2",
        authorName = "Alex Muster",
        bodyHtml = "Hallo",
        bodyPlain = "Hallo",
        contentRaw = "Hallo",
        isWritable = false,
        mkdate = 1,
        chdate = 1,
    )

    private fun thread(id: String, orgId: String) = BlubberThread(
        id = id,
        orgId = orgId,
        contextType = BlubberContextType.PRIVATE,
        contextId = null,
        name = id,
        bodyHtml = null,
        isCommentable = true,
        isWritable = false,
        isFollowed = false,
        latestActivity = 1,
        mkdate = 1,
        chdate = 1,
    )

    private companion object {
        const val ORG = "org"
        const val OTHER_ORG = "other"
    }
}
