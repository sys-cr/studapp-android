// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import androidx.room.Room
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumReaction
import de.studapp2.open.data.persistence.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The forum stores against a real (Robolectric) SQLite. */
@RunWith(RobolectricTestRunner::class)
class ForumRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var discussions: ForumDiscussionRepositoryImpl
    private lateinit var postings: ForumPostingRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        discussions = ForumDiscussionRepositoryImpl(db.forumDao())
        postings = ForumPostingRepositoryImpl(db.forumDao())
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun threadsAndPostingsSurviveTheRoundTripInReadingOrder() = runBlocking {
        val old = discussion("d-old", activity = 10)
        val pinned = discussion("d-pinned", activity = 1).copy(isSticky = true, isClosed = true, typeName = "Regeln")
        val quiet = discussion("d-quiet", activity = null).copy(chdate = 20)
        discussions.reconcile(listOf(old, quiet, pinned), COURSE, ORG)
        val answer = posting("p2", "d-old", mkdate = 2).copy(parentId = "p1", isAnonymous = true)
        val first = posting("p1", "d-old", mkdate = 1).copy(reactions = listOf(ForumReaction("1", "👍", "u1")))
        postings.reconcile(listOf(answer, first), "d-old", ORG)

        assertEquals(listOf(pinned, quiet, old), discussions.ofCourse(COURSE, ORG))
        assertEquals(old, discussions.find("d-old", ORG))
        assertEquals(listOf(first, answer), postings.ofDiscussion("d-old", ORG))
    }

    @Test
    fun aVanishedThreadTakesItsPostingsAndNobodyElses() = runBlocking {
        discussions.reconcile(listOf(discussion("d1"), discussion("d2")), COURSE, ORG)
        discussions.reconcile(listOf(discussion("d3").copy(courseId = "c2")), "c2", ORG)
        discussions.reconcile(listOf(discussion("d1").copy(orgId = OTHER_ORG)), COURSE, OTHER_ORG)
        listOf("d1", "d2", "d3").forEach { postings.reconcile(listOf(posting("p-$it", it)), it, ORG) }
        postings.reconcile(listOf(posting("p-d1", "d1").copy(orgId = OTHER_ORG)), "d1", OTHER_ORG)

        discussions.reconcile(listOf(discussion("d2")), COURSE, ORG)

        assertNull(discussions.find("d1", ORG))
        assertEquals(emptyList<ForumPosting>(), postings.ofDiscussion("d1", ORG))
        assertEquals(1, postings.ofDiscussion("d2", ORG).size)
        assertEquals(1, postings.ofDiscussion("d3", ORG).size)
        assertEquals(1, postings.ofDiscussion("d1", OTHER_ORG).size)
        assertEquals(listOf("d2", "d3"), discussions.all(ORG).map { it.id })

        discussions.deleteCourse(COURSE, ORG)

        assertEquals(emptyList<ForumPosting>(), postings.ofDiscussion("d2", ORG))
        assertEquals(listOf("d3"), discussions.all(ORG).map { it.id })
        assertEquals(1, discussions.ofCourse(COURSE, OTHER_ORG).size)
    }

    @Test
    fun aCompleteFetchReplacesTheThreadsPostings() = runBlocking {
        discussions.reconcile(listOf(discussion("d1")), COURSE, ORG)
        postings.reconcile(listOf(posting("p1", "d1"), posting("p2", "d1", mkdate = 2)), "d1", ORG)
        postings.reconcile(listOf(posting("p2", "d1", mkdate = 2)), "d1", ORG)
        postings.upsertAll(listOf(posting("p3", "d1", mkdate = 3)))

        assertEquals(listOf("p2", "p3"), postings.ofDiscussion("d1", ORG).map { it.id })

        postings.deleteDiscussion("d1", ORG)
        assertEquals(emptyList<ForumPosting>(), postings.ofDiscussion("d1", ORG))
    }

    @Test
    fun theOpenerIsNotedAndForgottenPerThread() = runBlocking {
        discussions.reconcile(listOf(discussion("d1"), discussion("d2")), COURSE, ORG)

        discussions.setAuthor("u9", "Alex Muster", "d1", ORG)
        discussions.setAuthor(null, null, "d2", ORG)

        assertEquals("Alex Muster", discussions.find("d1", ORG)?.authorName)
        assertNull(discussions.find("d2", ORG)?.authorId)
        assertNull(discussions.find("d2", ORG)?.authorName)
    }

    @Test
    fun postingsAreCountedByAuthorWithoutTheAnonymousOnes() = runBlocking {
        postings.upsertAll(
            listOf(
                posting("p1", "d1"),
                posting("p2", "d1").copy(isAnonymous = true),
                posting("p3", "d2"),
                posting("p4", "d2").copy(authorId = "u2"),
                posting("p5", "d1").copy(orgId = OTHER_ORG),
            ),
        )

        assertEquals(mapOf("d1" to 1, "d2" to 1), postings.countsBy(setOf("u1"), ORG))
        assertEquals(emptyMap<String, Int>(), postings.countsBy(emptySet(), ORG))
    }

    @Test
    fun unreadableReactionsDoNotHideThePosting() = runBlocking {
        postings.upsertAll(listOf(posting("p1", "d1")))
        db.openHelper.writableDatabase.execSQL("UPDATE forum_postings SET reactionsJson = '{'")

        assertEquals(emptyList<ForumReaction>(), postings.ofDiscussion("d1", ORG).single().reactions)
    }

    private fun discussion(id: String, activity: Long? = 5) = ForumDiscussion(
        id = id,
        orgId = ORG,
        courseId = COURSE,
        title = "Thema $id",
        isSticky = false,
        isClosed = false,
        authorId = "u1",
        authorName = "Kim Beispiel",
        typeName = null,
        postingsCount = 2,
        unreadCount = 1,
        recentActivity = activity,
        mkdate = 1,
        chdate = 5,
    )

    private fun posting(id: String, discussionId: String, mkdate: Long = 1) = ForumPosting(
        id = id,
        orgId = ORG,
        discussionId = discussionId,
        parentId = null,
        bodyHtml = "<p>Text</p>",
        bodyPlain = "Text",
        isAnonymous = false,
        authorId = "u1",
        authorName = "Kim Beispiel",
        reactions = emptyList(),
        mkdate = mkdate,
        chdate = mkdate,
    )

    private companion object {
        const val ORG = "studip.example.org"
        const val OTHER_ORG = "uni.example.org"
        const val COURSE = "c1"
    }
}
