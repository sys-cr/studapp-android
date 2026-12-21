// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

/**
 * The page tree of one unit: the root and every page `descendants` returned,
 * linked through their parents.
 *
 * [order] is the depth-first walk the web uses for "previous" and "next":
 * a page, then its subpages by `position`, then its next sibling. Pages whose
 * parent is not in the tree (filtered by the instance, or beyond the cap) are
 * left out, because they cannot be placed.
 *
 * @property truncated The instance had more pages than the app reads
 *   ([CoursewareDecoder.MAX_TREE_PAGES]); the table of contents then ends
 *   with a jump to the web.
 */
class CoursewareTree(
    val unitId: String,
    val root: CoursewareElement,
    descendants: List<CoursewareElement>,
    val truncated: Boolean = false,
) {
    private val children: Map<String, List<CoursewareElement>>
    private val depths = HashMap<String, Int>()

    /** Every reachable page in depth-first order, the root first. */
    val order: List<CoursewareElement>

    private val index: Map<String, Int>

    init {
        // Input order breaks ties of equal positions, as the instance sorted them.
        children = descendants
            .filter { it.id != root.id && it.parentId != null }
            .withIndex()
            .groupBy({ it.value.parentId!! }, { it })
            .mapValues { (_, list) -> list.sortedWith(compareBy({ it.value.position }, { it.index })).map { it.value } }
        val walk = ArrayList<CoursewareElement>()
        val seen = HashSet<String>()
        // Iterative, so a deep or hostile tree cannot overflow the stack.
        val stack = ArrayDeque<Pair<CoursewareElement, Int>>()
        stack.addLast(root to 0)
        while (stack.isNotEmpty()) {
            val (element, depth) = stack.removeLast()
            if (!seen.add(element.id)) continue
            walk += element
            depths[element.id] = depth
            children[element.id].orEmpty().asReversed().forEach { stack.addLast(it to depth + 1) }
        }
        order = walk
        index = walk.withIndex().associate { it.value.id to it.index }
    }

    /** The page with [id], if it is in the tree. */
    fun element(id: String): CoursewareElement? = index[id]?.let { order[it] }

    /** Whether [id] is a page of this tree. */
    operator fun contains(id: String): Boolean = id in index

    /** The direct subpages of [id] in their order. */
    fun childrenOf(id: String): List<CoursewareElement> = if (id in index) children[id].orEmpty() else emptyList()

    /** Nesting level of [id]: 0 for the root, 1 for its subpages … */
    fun depthOf(id: String): Int = depths[id] ?: 0

    /** The page before [id] in reading order. */
    fun previous(id: String): CoursewareElement? = index[id]?.takeIf { it > 0 }?.let { order[it - 1] }

    /** The page after [id] in reading order. */
    fun next(id: String): CoursewareElement? = index[id]?.takeIf { it < order.lastIndex }?.let { order[it + 1] }

    /** Pages from the root down to [id], both included; empty when [id] is not in the tree. */
    fun path(id: String): List<CoursewareElement> {
        if (id !in index) return emptyList()
        val byId = order.associateBy { it.id }
        val path = ArrayList<CoursewareElement>()
        var current: CoursewareElement? = byId[id]
        while (current != null && path.size <= order.size) {
            path += current
            current = current.parentId?.let(byId::get)
        }
        return path.asReversed()
    }
}
