// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.forum

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ForumWebLinkTest {

    @Test
    fun `the page follows the release`() {
        listOf("6.0", "6.0.4", "5.4.1").forEach {
            assertEquals("dispatch.php/course/forum/index?cid=c1", ForumWebLink.path("c1", it), it)
            assertFalse(ForumWebLink.hasRedesignedForum(it), it)
        }
        listOf("6.1", "6.1.0", "6.3.alpha", "6.10", "7.0", null, "", "unbekannt").forEach {
            assertEquals("dispatch.php/course/forum/topics?cid=c1", ForumWebLink.path("c1", it), "$it")
        }
    }

    @Test
    fun `only a plain course id gets into an address`() {
        listOf("", "c1&x=1", "../c1", "c1#x", "c 1").forEach { assertNull(ForumWebLink.path(it, "6.2"), it) }
    }
}
