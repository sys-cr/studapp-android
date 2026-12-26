// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.sync.forum

import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumQuote
import de.studapp2.open.core.domain.forum.ForumReaction
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.data.testing.ForumFixtures
import de.studapp2.open.data.testing.ForumFixtures.AUTHOR
import de.studapp2.open.data.testing.ForumFixtures.COURSE
import de.studapp2.open.data.testing.ForumFixtures.DISCUSSION
import de.studapp2.open.data.testing.ForumFixtures.FIRST_POSTING
import de.studapp2.open.data.testing.ForumFixtures.SECOND_POSTING
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** The forum sync over a real client, answered with recorded Stud.IP documents. */
class ForumSyncServiceTest {

    private val discussions = FakeForumDiscussions()
    private val postings = FakeForumPostings()
    private val requests = mutableListOf<HttpRequestData>()

    /** What the forum routes answer; `/users/me` always works unless [userKnown] is off. */
    private var forum: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { ok(it) }
    private var userKnown = true

    private val openReplies = OpenForumReplies()
    private val service = service()

    private fun service() = ForumSyncService(
        client = ForumFixtures.client { request ->
            requests += request
            if (request.url.encodedPath.endsWith("/users/me")) {
                if (!userKnown) throw UnknownHostException()
                json("""{"data":{"id":"$AUTHOR","type":"users","attributes":{"formatted-name":"Kim Beispiel"}}}""")
            } else {
                forum(request)
            }
        },
        discussions = discussions,
        postings = postings,
        openReplies = openReplies,
    )

    @Test
    fun `the course's threads are read with their type, without their authors`() = runTest {
        assertEquals(ForumSyncResult.Synced, service.syncDiscussions(COURSE, ORG))

        assertEquals("Fragen", discussions.stored.single().typeName)
        val request = requests.single { "forum-discussions" in it.url.encodedPath }
        assertEquals("/jsonapi.php/v1/courses/$COURSE/forum-discussions", request.url.encodedPath)
        assertEquals("discussion-type", request.url.parameters["include"])
    }

    @Test
    fun `postings are read with authors and reactions`() = runTest {
        assertEquals(ForumSyncResult.Synced, service.syncPostings(DISCUSSION, COURSE, ORG))

        assertEquals(listOf(FIRST_POSTING, SECOND_POSTING), postings.stored.map { it.id })
        assertEquals("Kim Beispiel", postings.stored.first().authorName)
        assertEquals("author,reactions", requests.first { "postings" in it.url.encodedPath }.url.parameters["include"])
    }

    @Test
    fun `the opener is known from the opening posting and survives the next list`() = runTest {
        service.syncDiscussions(COURSE, ORG)
        assertNull(discussions.stored.single().authorId)

        service.syncPostings(DISCUSSION, COURSE, ORG)
        service.syncDiscussions(COURSE, ORG)

        assertEquals("Kim Beispiel", discussions.stored.single().authorName)
        assertEquals(AUTHOR, discussions.stored.single().authorId)
    }

    @Test
    fun `an anonymous opening posting names nobody, not even the reader who wrote it`() = runTest {
        service.syncDiscussions(COURSE, ORG)
        service.syncPostings(DISCUSSION, COURSE, ORG)
        forum = { request ->
            val answer = ForumFixtures.text(ForumFixtures.DISCUSSION_POSTINGS)
            if (request.url.encodedPath.endsWith("/postings")) {
                json(answer.replaceFirst("\"anonymous\": false", "\"anonymous\": true"))
            } else {
                ok(request)
            }
        }

        service.syncPostings(DISCUSSION, COURSE, ORG)

        assertTrue(postings.stored.first().isAnonymous)
        assertEquals(AUTHOR, postings.stored.first().authorId)
        assertNull(discussions.stored.single().authorId)
        assertNull(discussions.stored.single().authorName)
    }

    @Test
    fun `the overview marks threads the person wrote in and subscribed to`() = runTest {
        forum = marks(mine = true, subscriptions = subscription(TOPIC, "all"))

        assertEquals(ForumSyncResult.Synced, service.syncMarkedDiscussions(COURSE, ORG))

        val thread = discussions.stored.single()
        assertTrue(thread.isMine && thread.isSubscribed)
        assertEquals(listOf(AUTHOR), requests.mapNotNull { it.url.parameters["filter[user-ids]"] })
        val asked = requests.single { "forum-subscriptions" in it.url.encodedPath }
        assertEquals("subject", asked.url.parameters["include"])

        // The course's own list does not ask for the marks, and keeps them.
        requests.clear()
        service.syncDiscussions(COURSE, ORG)
        assertEquals(1, requests.size)
        assertTrue(discussions.stored.single().run { isMine && isSubscribed })
    }

    @Test
    fun `switching a thread off outweighs its subscribed topic`() = runTest {
        forum = marks(mine = false, "${subscription(TOPIC, "all")},${subscription(DISCUSSION, "none")}")

        service.syncMarkedDiscussions(COURSE, ORG)

        assertFalse(discussions.stored.single().run { isMine || isSubscribed })
    }

    @Test
    fun `marks the server does not tell stay as they were`() = runTest {
        forum = marks(mine = true, subscription(DISCUSSION, "replies_only"))
        service.syncMarkedDiscussions(COURSE, ORG)
        forum = { request ->
            val isMark = "forum-subscriptions" in request.url.encodedPath ||
                "filter[user-ids]" in request.url.parameters
            if (isMark) error(HttpStatusCode.Forbidden) else ok(request)
        }

        assertEquals(ForumSyncResult.Synced, service.syncMarkedDiscussions(COURSE, ORG))

        assertTrue(discussions.stored.single().run { isMine && isSubscribed })
    }

    @Test
    fun `an empty forum costs the overview one request`() = runTest {
        forum = { json("""{"data":[]}""") }

        assertEquals(ForumSyncResult.Synced, service.syncMarkedDiscussions(COURSE, ORG))

        assertEquals(1, requests.size)
    }

    /** The recorded thread, with the answers that say what the person has to do with it. */
    private fun marks(
        mine: Boolean,
        subscriptions: String,
    ): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { request ->
        when {
            "forum-subscriptions" in request.url.encodedPath -> json("""{"data":[$subscriptions]}""")
            "filter[user-ids]" in request.url.parameters && !mine -> json("""{"data":[]}""")
            else -> ok(request)
        }
    }

    private fun subscription(subject: String, notification: String) =
        """{"type":"forum-subscriptions","id":"$subject","attributes":{"notification-type":"$notification"},""" +
            """"relationships":{"subject":{"data":{"type":"forum-topics","id":"$subject"}}}}"""

    @Test
    fun `a denied forum drops what was stored of the course`() = runTest {
        service.syncDiscussions(COURSE, ORG)
        forum = { error(HttpStatusCode.Forbidden) }

        assertEquals(ForumSyncResult.Denied, service.syncDiscussions(COURSE, ORG))
        assertTrue(discussions.stored.isEmpty())

        forum = { ok(it) }
        service.syncDiscussions(COURSE, ORG)
        forum = { error(HttpStatusCode.Forbidden) }
        assertEquals(ForumSyncResult.Denied, service.syncPostings(DISCUSSION, COURSE, ORG))
        assertTrue(discussions.stored.isEmpty())
    }

    @Test
    fun `a failure leaves the store alone, a missing course or thread empties it`() = runTest {
        service.syncDiscussions(COURSE, ORG)
        service.syncPostings(DISCUSSION, COURSE, ORG)
        val stored = discussions.stored.toList()

        forum = { error(HttpStatusCode.InternalServerError) }
        assertEquals(ForumSyncResult.Failed, service.syncDiscussions(COURSE, ORG))
        forum = { throw UnknownHostException() }
        assertEquals(ForumSyncResult.Failed, service.syncDiscussions(COURSE, ORG))
        forum = { json("<html>Portal</html>") }
        assertEquals(ForumSyncResult.Failed, service.syncDiscussions(COURSE, ORG))

        assertEquals(stored, discussions.stored)
        assertEquals(2, postings.stored.size)

        forum = { error(HttpStatusCode.NotFound) }
        assertEquals(ForumSyncResult.Missing, service.syncPostings(DISCUSSION, COURSE, ORG))
        assertTrue(postings.stored.isEmpty())
        assertEquals(stored, discussions.stored)
        assertEquals(ForumSyncResult.Missing, service.syncDiscussions(COURSE, ORG))
        assertTrue(discussions.stored.isEmpty())
    }

    @Test
    fun `a reply names its thread and the quoted posting and is stored under the own name`() = runTest {
        val quote = ForumQuote(FIRST_POSTING, "Anonym", "Frage")

        assertEquals(ForumReplyResult.Sent, reply("Antwort", quote))

        val body = body(requests.single { it.method == HttpMethod.Post })
        val attributes = body.getValue("attributes").jsonObject
        assertEquals("false", attributes.getValue("anonymous").jsonPrimitive.content)
        assertEquals(
            "<blockquote><p><strong>Anonym:</strong></p><p>Frage</p></blockquote><p>Antwort</p>",
            attributes.getValue("content").jsonPrimitive.content,
        )
        assertEquals(DISCUSSION, related(body, "discussion"))
        assertEquals(FIRST_POSTING, related(body, "posting"))
        assertEquals("Kim Beispiel", postings.stored.single().authorName)
    }

    @Test
    fun `a refused reply failed and leaves nothing behind`() = runTest {
        forum = { error(HttpStatusCode.Forbidden) }

        assertEquals(ForumReplyResult.Failed, reply("Antwort"))
        assertEquals(1, requests.count { it.method == HttpMethod.Post })
        assertTrue(postings.stored.isEmpty())
    }

    @Test
    fun `a reply that arrived without an answer counts as sent`() = runTest {
        forum = { request ->
            if (request.method == HttpMethod.Post) throw SocketTimeoutException()
            ok(request)
        }

        assertEquals(ForumReplyResult.Sent, reply(SECOND_TEXT))
        assertEquals(1, requests.count { it.method == HttpMethod.Post })
    }

    @Test
    fun `an earlier posting with the same text does not count as the reply`() = runTest {
        service.syncPostings(DISCUSSION, COURSE, ORG)
        forum = { request ->
            if (request.method == HttpMethod.Post) error(HttpStatusCode.InternalServerError) else ok(request)
        }

        assertEquals(ForumReplyResult.Failed, reply(SECOND_TEXT))
    }

    @Test
    fun `an own posting with other text is not the reply, and does not block the next try`() = runTest {
        forum = { request ->
            if (request.method == HttpMethod.Post) throw SocketTimeoutException()
            ok(request)
        }

        assertEquals(ForumReplyResult.Failed, reply("Etwas anderes"))
        forum = { ok(it) }
        assertEquals(ForumReplyResult.Sent, reply("Etwas anderes"))
    }

    @Test
    fun `sending an open reply again asks first and does not post twice`() = runTest {
        forum = { throw SocketTimeoutException() }
        assertEquals(ForumReplyResult.Unconfirmed, reply(SECOND_TEXT))
        assertEquals(ForumReplyResult.Unconfirmed, reply(SECOND_TEXT))

        forum = { ok(it) }
        assertEquals(ForumReplyResult.Sent, reply(SECOND_TEXT))

        assertEquals(1, requests.count { it.method == HttpMethod.Post })
    }

    @Test
    fun `leaving the thread does not forget an open reply`() = runTest {
        forum = { throw SocketTimeoutException() }
        reply(SECOND_TEXT)
        forum = { ok(it) }

        val reopened = service()

        assertEquals(ForumReplyResult.Sent, reopened.reply(SECOND_TEXT, null, DISCUSSION, COURSE, ORG))
        assertEquals(1, requests.count { it.method == HttpMethod.Post })
    }

    @Test
    fun `a reply the server ran out of time for is open, not refused`() = runTest {
        forum = { request ->
            if (request.method == HttpMethod.Post) respond("", HttpStatusCode.RequestTimeout) else ok(request)
        }

        assertEquals(ForumReplyResult.Sent, reply(SECOND_TEXT))
    }

    @Test
    fun `other text is held back when the open reply turns out to have arrived`() = runTest {
        forum = { throw SocketTimeoutException() }
        reply(SECOND_TEXT)
        forum = { ok(it) }

        assertEquals(ForumReplyResult.EarlierArrived, reply("Neuer Text"))
        assertEquals(1, requests.count { it.method == HttpMethod.Post })
        assertEquals(ForumReplyResult.Sent, reply("Neuer Text"))
        assertEquals(2, requests.count { it.method == HttpMethod.Post })
    }

    @Test
    fun `an open reply that never arrived is posted on the next try`() = runTest {
        forum = { throw SocketTimeoutException() }
        reply("Neu")
        forum = { request ->
            if (request.method == HttpMethod.Get) json("""{"data":[]}""") else ok(request)
        }

        assertEquals(ForumReplyResult.Sent, reply("Neu"))
        assertEquals(2, requests.count { it.method == HttpMethod.Post })
    }

    @Test
    fun `without a known person an open reply stays open`() = runTest {
        userKnown = false
        forum = { throw SocketTimeoutException() }

        assertEquals(ForumReplyResult.Unconfirmed, reply("Neu"))
    }

    @Test
    fun `a reaction is placed and taken back, in the store as well`() = runTest {
        service.syncPostings(DISCUSSION, COURSE, ORG)
        val second = postings.stored.last()

        assertTrue(service.toggleReaction(second, "👍"))

        val body = body(requests.single { it.method == HttpMethod.Post })
        assertEquals("👍", body.getValue("attributes").jsonObject.getValue("emoji").jsonPrimitive.content)
        assertEquals(SECOND_POSTING, related(body, "posting"))
        assertEquals(listOf(ForumReaction("1", "👍", AUTHOR)), postings.stored.last().reactions)

        assertTrue(service.toggleReaction(postings.stored.last(), "👍"))
        val removal = requests.single { it.method == HttpMethod.Delete }
        assertEquals("/jsonapi.php/v1/forum-posting-reactions/1", removal.url.encodedPath)
        assertEquals(emptyList<ForumReaction>(), postings.stored.last().reactions)
    }

    @Test
    fun `a reaction taken back elsewhere is gone, any other refusal is reported`() = runTest {
        service.syncPostings(DISCUSSION, COURSE, ORG)
        val first = postings.stored.first()

        forum = { error(HttpStatusCode.Forbidden) }
        assertFalse(service.toggleReaction(first, "👍"))
        forum = { throw UnknownHostException() }
        assertFalse(service.toggleReaction(first, "🚀"))
        assertEquals(1, postings.stored.first().reactions.size)

        forum = { error(HttpStatusCode.NotFound) }
        assertTrue(service.toggleReaction(first, "👍"))
        assertEquals(emptyList<ForumReaction>(), postings.stored.first().reactions)
    }

    @Test
    fun `an empty reply is not sent`() = runTest {
        assertEquals(ForumReplyResult.Failed, reply("  \n"))
        assertNull(requests.firstOrNull { it.method == HttpMethod.Post })
    }

    private suspend fun reply(text: String, quote: ForumQuote? = null) =
        service.reply(text, quote, DISCUSSION, COURSE, ORG)

    /** The recorded answer to [request]. */
    private fun MockRequestHandleScope.ok(request: HttpRequestData): HttpResponseData {
        val path = request.url.encodedPath
        val fixture = when {
            request.method == HttpMethod.Delete -> return respond("", HttpStatusCode.NoContent)
            path.endsWith("/forum-posting-reactions") -> ForumFixtures.REACTION_CREATED
            path.endsWith("/forum-postings") -> ForumFixtures.POSTING_CREATED
            path.endsWith("/postings") -> ForumFixtures.DISCUSSION_POSTINGS
            else -> ForumFixtures.COURSE_DISCUSSIONS
        }
        return json(ForumFixtures.text(fixture))
    }

    private fun MockRequestHandleScope.json(content: String) =
        respond(content, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))

    private fun MockRequestHandleScope.error(status: HttpStatusCode) = respond(
        """{"errors":[{"status":"${status.value}"}]}""",
        status,
        headersOf(HttpHeaders.ContentType, "application/vnd.api+json"),
    )

    private suspend fun body(request: HttpRequestData): JsonObject =
        Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("data").jsonObject

    private fun related(body: JsonObject, name: String): String = body.getValue("relationships").jsonObject
        .getValue(name).jsonObject.getValue("data").jsonObject.getValue("id").jsonPrimitive.content

    private companion object {
        const val TOPIC = "70000000000000000000000000000001"
        const val ORG = "studip.example.org"

        /** Text of the second recorded posting. */
        const val SECOND_TEXT = "Nutze das Majorantenkriterium."
    }
}

private class FakeForumDiscussions : ForumDiscussionRepository {
    val stored = mutableListOf<ForumDiscussion>()

    override suspend fun ofCourse(courseId: String, orgId: String) = stored.filter { it.courseId == courseId }

    override suspend fun find(id: String, orgId: String) = stored.firstOrNull { it.id == id }

    override suspend fun all(orgId: String) = stored.toList()

    override suspend fun reconcile(discussions: List<ForumDiscussion>, courseId: String, orgId: String) {
        deleteCourse(courseId, orgId)
        stored += discussions
    }

    override suspend fun setAuthor(authorId: String?, authorName: String?, id: String, orgId: String) =
        stored.replaceAll { if (it.id == id) it.copy(authorId = authorId, authorName = authorName) else it }

    override suspend fun deleteCourse(courseId: String, orgId: String) {
        stored.removeAll { it.courseId == courseId }
    }
}

private class FakeForumPostings : ForumPostingRepository {
    val stored = mutableListOf<ForumPosting>()

    override suspend fun ofDiscussion(discussionId: String, orgId: String) =
        stored.filter { it.discussionId == discussionId }

    override suspend fun countsBy(authorIds: Set<String>, orgId: String): Map<String, Int> =
        stored.filter { !it.isAnonymous && it.authorId in authorIds }.groupingBy { it.discussionId }.eachCount()

    override suspend fun reconcile(postings: List<ForumPosting>, discussionId: String, orgId: String) {
        deleteDiscussion(discussionId, orgId)
        stored += postings
    }

    override suspend fun upsertAll(postings: List<ForumPosting>) = postings.forEach { posting ->
        val index = stored.indexOfFirst { it.id == posting.id }
        if (index >= 0) stored[index] = posting else stored += posting
    }

    override suspend fun deleteDiscussion(discussionId: String, orgId: String) {
        stored.removeAll { it.discussionId == discussionId }
    }
}
