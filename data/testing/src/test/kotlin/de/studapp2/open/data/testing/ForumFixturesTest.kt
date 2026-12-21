// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The recorded forum answers are complete, belong together and carry no real address. */
class ForumFixturesTest {

    @Test
    fun `list and single documents are read, with what they include`() {
        assertEquals(ForumFixtures.DISCUSSION, ForumFixtures.data(ForumFixtures.COURSE_DISCUSSIONS).single().id)
        assertEquals(
            listOf(ForumFixtures.FIRST_POSTING, ForumFixtures.SECOND_POSTING),
            ForumFixtures.data(ForumFixtures.DISCUSSION_POSTINGS).map { it.id },
        )
        assertEquals("forum-posting-reactions", ForumFixtures.data(ForumFixtures.REACTION_CREATED).single().type)
        assertTrue(ForumFixtures.included(ForumFixtures.DISCUSSION_POSTINGS).any { it.id == ForumFixtures.AUTHOR })
        assertTrue(ForumFixtures.included(ForumFixtures.REACTION_CREATED).isEmpty())
        assertThrows(IllegalStateException::class.java) { ForumFixtures.text("missing.json") }
    }

    @Test
    fun `the client reads a recorded answer like a real one`() = runTest {
        val client = ForumFixtures.client {
            respond(
                ForumFixtures.text(ForumFixtures.COURSE_DISCUSSIONS),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "application/vnd.api+json"),
            )
        }

        val ids = client.fetchList("/courses/${ForumFixtures.COURSE}/forum-discussions") { it.id }

        assertEquals(listOf(ForumFixtures.DISCUSSION), ids)
    }
}
