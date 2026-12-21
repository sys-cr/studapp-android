// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberRange
import de.studapp2.open.core.domain.blubber.BlubberRangeSet
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.data.persistence.entity.BlubberCommentEntity
import de.studapp2.open.data.persistence.repository.BlubberCommentRepositoryImpl
import de.studapp2.open.data.persistence.repository.BlubberThreadRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The chat store on a real database: windows, tenant isolation, local state. */
@RunWith(AndroidJUnit4::class)
class BlubberStoreTest {

    private lateinit var db: AppDatabase
    private lateinit var threads: BlubberThreadRepositoryImpl
    private lateinit var comments: BlubberCommentRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .build()
        threads = BlubberThreadRepositoryImpl(db.blubberThreadDao())
        comments = BlubberCommentRepositoryImpl(db.blubberCommentDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun aWindowReturnsTheNewestMessagesBeforeAPointInTime() = runBlocking {
        db.blubberCommentDao().insertAll((1..10).map { comment("c$it", START + it * 10) })

        val newest = comments.window(THREAD, ORG, before = null, limit = 3)
        assertEquals(listOf("c8", "c9", "c10"), newest.map { it.id })

        val older = comments.window(THREAD, ORG, before = START + 50, limit = 2)
        assertEquals(listOf("c3", "c4"), older.map { it.id })
    }

    @Test
    fun aChannelOfAnotherInstitutionIsInvisible() = runBlocking {
        db.blubberCommentDao().insertAll(listOf(comment("c1", START, orgId = "other")))
        assertEquals(emptyList<String>(), comments.all(THREAD, ORG).map { it.id })
        assertEquals(0, comments.count(THREAD, ORG))
        assertNull(threads.find(THREAD, ORG))
    }

    @Test
    fun aRefreshKeepsTheReadMarkerAndTheSyncState() = runBlocking {
        threads.upsertAll(listOf(thread(name = "Kanal")))
        threads.setLocalVisitedAt(START + 500, THREAD, ORG)
        val state = BlubberChannelSyncState(ranges = BlubberRangeSet().insert(BlubberRange(START, START + 100)))
        threads.setSyncState(state, THREAD, ORG)

        threads.upsertAll(listOf(thread(name = "Kanal, umbenannt")))

        val stored = threads.find(THREAD, ORG)
        assertEquals("Kanal, umbenannt", stored?.name)
        assertEquals(START + 500, stored?.localVisitedAt)
        assertEquals(state, threads.syncState(THREAD, ORG))
    }

    @Test
    fun aCompleteListFetchDropsChannelsTheServerNoLongerLists() = runBlocking {
        threads.upsertAll(listOf(thread(id = "t1"), thread(id = "t2")))
        threads.reconcileAll(listOf(thread(id = "t2")), ORG)
        assertEquals(listOf("t2"), threads.all(ORG).map { it.id })
    }

    @Test
    fun theCourseChannelIsFoundByItsCourse() = runBlocking {
        threads.upsertAll(
            listOf(thread(id = "t9", contextType = BlubberContextType.COURSE, contextId = "course-1")),
        )
        assertEquals("t9", threads.threadForCourse("course-1", ORG)?.id)
        assertNull(threads.threadForCourse("course-2", ORG))
    }

    private fun thread(
        id: String = THREAD,
        name: String = "Kanal",
        contextType: BlubberContextType = BlubberContextType.PRIVATE,
        contextId: String? = null,
    ) = BlubberThread(
        id = id,
        orgId = ORG,
        contextType = contextType,
        contextId = contextId,
        name = name,
        bodyHtml = null,
        isCommentable = true,
        isWritable = false,
        isFollowed = false,
        latestActivity = START,
        mkdate = START,
        chdate = START,
    )

    private fun comment(id: String, mkdate: Long, orgId: String = ORG) = BlubberCommentEntity(
        id = id,
        orgId = orgId,
        threadId = THREAD,
        authorId = "u1",
        authorName = "Jemand",
        authorAvatarUrl = null,
        bodyHtml = "Text",
        bodyPlain = "Text",
        contentRaw = "Text",
        isWritable = false,
        mkdate = mkdate,
        chdate = mkdate,
    )

    private companion object {
        const val ORG = "org"
        const val THREAD = "t1"
        const val START = 1_750_000_000L
    }
}
