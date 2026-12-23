// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import de.studapp2.open.core.domain.forum.ForumReaction
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import de.studapp2.open.data.testing.ForumFixtures
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant

/** The forum mappers against recorded answers of Stud.IP. */
class JsonApiForumMappersTest {

    private val postings = ForumFixtures.data(ForumFixtures.DISCUSSION_POSTINGS)
    private val included = ForumIncluded.of(ForumFixtures.included(ForumFixtures.DISCUSSION_POSTINGS))

    @Test
    fun `a thread carries title, type, counts and last activity`() {
        val thread = thread(ForumFixtures.data(ForumFixtures.COURSE_DISCUSSIONS).single())

        assertEquals(ForumFixtures.DISCUSSION, thread.id)
        assertEquals("Frage zu Blatt 3", thread.title)
        assertEquals("Fragen", thread.typeName)
        assertEquals(ForumFixtures.COURSE, thread.courseId)
        assertEquals(2, thread.postingsCount)
        assertEquals(0, thread.unreadCount)
        assertEquals(Instant.parse("2026-12-19T10:26:13Z").epochSecond, thread.recentActivity)
        assertFalse(thread.isClosed)
        assertFalse(thread.isSticky)
    }

    @Test
    fun `the person the server names as opener is not taken over`() {
        val recorded = ForumFixtures.data(ForumFixtures.COURSE_DISCUSSIONS).single()
        assertEquals(ForumFixtures.AUTHOR, recorded.relId("user"))

        val thread = thread(recorded)
        assertNull(thread.authorId)
        assertNull(thread.authorName)

        // What the opening posting told before is kept.
        val known = thread.copy(authorId = "u9", authorName = "Alex Muster")
        val again = recorded.toForumDiscussion(ORG, ForumFixtures.COURSE, known = known)!!
        assertEquals("u9" to "Alex Muster", again.authorId to again.authorName)
        assertFalse(again.isMine || again.isSubscribed)

        // So are the person's own marks.
        val marked = known.copy(isMine = true, isSubscribed = true)
        val marksKept = recorded.toForumDiscussion(ORG, ForumFixtures.COURSE, known = marked)!!
        assertTrue(marksKept.isMine && marksKept.isSubscribed)
    }

    @Test
    fun `a subscription names its subject and whether it notifies`() {
        fun subscription(notification: String, subject: String?) = JsonApiResourceObject(
            "s1",
            "forum-subscriptions",
            attributes = buildJsonObject { put("notification-type", notification) },
            relationships = subject?.let {
                buildJsonObject {
                    putJsonObject("subject") { putJsonObject("data") { put("id", it) } }
                }
            },
        )

        assertEquals("d1" to true, subscription("all", "d1").toForumSubscription())
        assertEquals("d1" to true, subscription("replies_only", "d1").toForumSubscription())
        assertEquals("d1" to false, subscription("none", "d1").toForumSubscription())
        assertNull(subscription("all", null).toForumSubscription())
        assertNull(postings.first().toForumSubscription())
    }

    @Test
    fun `a closing date closes the thread and an empty activity falls back to the change`() {
        val recorded = ForumFixtures.data(ForumFixtures.COURSE_DISCUSSIONS).single()
        val closed = recorded.copy(
            attributes = recorded.attributes.with("closed-at", "2026-12-20T10:00:00+01:00").with("sticky", true),
            meta = JsonObject(mapOf("recent-activity" to JsonPrimitive(""), "postings-count" to JsonPrimitive(-1))),
        )

        val thread = thread(closed)

        assertTrue(thread.isClosed)
        assertTrue(thread.isSticky)
        assertNull(thread.recentActivity)
        assertEquals(thread.chdate, thread.activityAt)
        assertEquals(0, thread.postingsCount)
    }

    @Test
    fun `postings carry author, parent, unwrapped body and reactions`() {
        val (first, second) = postings.mapNotNull { it.toForumPosting(ORG, "d", null, included) }

        assertEquals("Hat jemand Aufgabe 2b verstanden?", first.bodyHtml)
        assertEquals("Hat jemand Aufgabe 2b verstanden?", first.bodyPlain)
        assertEquals("Kim Beispiel", first.authorName)
        assertEquals(ForumFixtures.DISCUSSION, first.discussionId)
        assertNull(first.parentId)
        assertEquals(listOf(ForumReaction("1", "👍", ForumFixtures.AUTHOR)), first.reactions)
        assertEquals(ForumFixtures.FIRST_POSTING, second.parentId)
        assertEquals(emptyList<ForumReaction>(), second.reactions)
    }

    @Test
    fun `an anonymous posting never keeps a name, and only the person's own keeps the id`() {
        val recorded = postings.first()
        val anonymous = recorded.copy(attributes = recorded.attributes.with("anonymous", true))

        val own = anonymous.toForumPosting(ORG, "d", currentUserId = ForumFixtures.AUTHOR, included)!!
        val others = anonymous.toForumPosting(ORG, "d", currentUserId = "someone-else", included)!!

        assertTrue(own.isAnonymous)
        assertNull(own.authorName)
        assertEquals(ForumFixtures.AUTHOR, own.authorId)
        assertNull(others.authorName)
        assertNull(others.authorId)
    }

    @Test
    fun `missing attributes and other types do not break a page`() {
        val bare = JsonApiResourceObject("p", "forum-postings", attributes = buildJsonObject { put("content", "x") })

        val posting = bare.toForumPosting(ORG, "d1", null)!!

        assertEquals("d1", posting.discussionId)
        assertEquals("", posting.bodyHtml)
        assertNull(posting.authorId)
        assertEquals(0L, posting.mkdate)
        assertNull(bare.toForumDiscussion(ORG, "c"))
        assertNull(bare.toForumReaction())
        assertNull(JsonApiResourceObject("p", "forum-postings").toForumPosting(ORG, "d", null))
        assertNull(JsonApiResourceObject("r", "forum-posting-reactions").toForumReaction())
    }

    private fun thread(resource: JsonApiResourceObject) = resource.toForumDiscussion(
        ORG,
        ForumFixtures.COURSE,
        forumTypeNames(ForumFixtures.included(ForumFixtures.COURSE_DISCUSSIONS)),
    )!!

    private fun JsonObject?.with(key: String, value: Any) = JsonObject(
        orEmpty() + (key to if (value is Boolean) JsonPrimitive(value) else JsonPrimitive(value.toString())),
    )

    private companion object {
        const val ORG = "studip.example.org"
    }
}
