// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoursewareTreeTest {

    @Test
    fun `the recorded tree in depth-first order`() {
        val tree = CoursewareFixtures.tree()

        assertEquals(listOf("1", "2", "3", "4", "5", "7", "8", "9", "10", "11"), tree.order.map { it.id })
        assertEquals(5, tree.depthOf("10"))
        assertEquals(listOf("2", "5"), tree.childrenOf("1").map { it.id })
        assertEquals(listOf("1", "5", "7", "8", "9", "10"), tree.path("10").map { it.id })
    }

    @Test
    fun `previous and next follow the walk`() {
        val tree = CoursewareFixtures.tree()

        assertNull(tree.previous("1"))
        assertEquals("2", tree.next("1")?.id)
        assertEquals("5", tree.next("4")?.id)
        assertEquals("4", tree.previous("5")?.id)
        assertNull(tree.next("11"))
        assertNull(tree.next("999"))
    }

    @Test
    fun `children are ordered by position whatever the answer order`() {
        val root = element("1", null, 0)
        val tree = CoursewareTree("u", root, listOf(element("3", "1", 1), element("2", "1", 0), element("4", "2", 0)))

        assertEquals(listOf("1", "2", "4", "3"), tree.order.map { it.id })
    }

    @Test
    fun `orphans and cycles are left out`() {
        val root = element("1", null, 0)
        val tree = CoursewareTree(
            "u",
            root,
            listOf(element("2", "1", 0), element("3", "9", 0), element("4", "5", 0), element("5", "4", 0)),
        )
        assertEquals(listOf("1", "2"), tree.order.map { it.id })
        assertFalse("3" in tree)
        assertTrue(tree.childrenOf("3").isEmpty())
    }

    @Test
    fun `a deep tree does not overflow`() {
        val root = element("1", null, 0)
        val chain = (2..5_000).map { element(it.toString(), (it - 1).toString(), 0) }
        val tree = CoursewareTree("u", root, chain)
        assertEquals(5_000, tree.order.size)
        assertEquals(4_999, tree.depthOf("5000"))
    }

    @Test
    fun `more than 2000 pages are cut and flagged`() {
        val root = element("1", null, 0)
        val many = (2..2_100).map { element(it.toString(), "1", it) }
        val pages = many.map {
            kotlinx.serialization.json.Json.parseToJsonElement(
                """{"type":"courseware-structural-elements","id":"${it.id}","attributes":{"position":${it.position}},
                   "relationships":{"parent":{"data":{"id":"1"}}}}""",
            ) as kotlinx.serialization.json.JsonObject
        }
        val tree = CoursewareDecoder.tree("u", root, pages, more = false)
        assertTrue(tree.truncated)
        assertEquals(CoursewareDecoder.MAX_TREE_PAGES + 1, tree.order.size)
    }

    private fun element(id: String, parent: String?, position: Int) =
        CoursewareElement(id, "P$id", position, parent, true, CoursewarePurpose.Content, false)
}
