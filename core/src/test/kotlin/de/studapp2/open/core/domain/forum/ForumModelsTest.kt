// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.forum

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ForumModelsTest {

    private val posting = ForumPosting(
        id = "p1",
        orgId = "org",
        discussionId = "d1",
        parentId = null,
        bodyHtml = "",
        bodyPlain = "",
        isAnonymous = false,
        authorId = "u1",
        authorName = "Kim",
        reactions = listOf(
            ForumReaction("1", "👍", "u1"),
            ForumReaction("2", "🚀", "u2"),
            ForumReaction("3", "👍", "u2"),
            ForumReaction("4", "👍", null),
        ),
        mkdate = 0,
        chdate = 0,
    )

    @Test
    fun `reactions are counted per emoji in order of appearance`() {
        assertEquals(
            listOf(ForumReactionTally("👍", 3, isMine = false), ForumReactionTally("🚀", 1, isMine = true)),
            posting.copy(reactions = posting.reactions.filterNot { it.id == "3" } + ForumReaction("5", "👍", "u3"))
                .reactionTallies("u2"),
        )
    }

    @Test
    fun `an unknown reader owns no reaction, not even one without a person`() {
        assertEquals(listOf(false, false), posting.reactionTallies(null).map { it.isMine })
        assertNull(posting.reactionOf(null, "👍"))
    }

    @Test
    fun `reactions of hidden people do not count`() {
        assertEquals(
            listOf(ForumReactionTally("👍", 2, isMine = true)),
            posting.reactionTallies("u1", hiddenAuthorIds = setOf("u2")),
        )
    }

    @Test
    fun `the own reaction is found by person and emoji`() {
        assertEquals("3", posting.reactionOf("u2", "👍")?.id)
        assertNull(posting.reactionOf("u1", "🚀"))
    }
}
