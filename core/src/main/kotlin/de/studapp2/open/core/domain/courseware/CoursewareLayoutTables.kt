// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

/**
 * Unwraps the layout tables of a text block. Authors put a picture next to
 * its text with a table (picture in the left cell, text in the right one,
 * as in Stud.IP's Courseware tutorial); on a phone such a table is read as
 * its cells one below the other, the picture where its cell was.
 *
 * A table counts as a layout table when all of these hold:
 * - it holds a picture (`img`), the reason such tables are written;
 * - it has no header cell, no header group and no caption (`th`, `thead`,
 *   `caption`), which mark a data table;
 * - no row has more than [MAX_COLUMNS] cells;
 * - it contains no further table.
 *
 * Every other table, in particular every data table, stays untouched and
 * keeps the renderer's table form (one line per row). Only tables outside
 * comments, `script` and `style` are considered, and a table still open at
 * the end of the input stays as it is.
 *
 * Unwrapping drops the `table`, `tbody`, `tfoot` and `tr` tags and turns
 * each cell into a `div` without attributes, so each cell is a block of its
 * own and its content keeps its order.
 */
internal object CoursewareLayoutTables {
    /** Most cells a row of a layout table has. */
    const val MAX_COLUMNS = 3

    private val STRUCTURE = setOf("table", "thead", "tbody", "tfoot", "tr", "td", "th", "caption")
    private val HEADER = setOf("th", "thead", "caption")

    /** One outermost table while it is read. */
    private class Candidate {
        val tags = ArrayList<MatchResult>()
        var image = false
        var header = false
        var nested = false
        var cells = 0
        var columns = 0

        val isLayout get() = image && !header && !nested && columns <= MAX_COLUMNS

        fun structure(tag: MatchResult, name: String, closing: Boolean) {
            tags += tag
            if (name in HEADER) header = true
            if (closing) return
            if (name == "tr") cells = 0
            if (name == "td") columns = maxOf(columns, ++cells)
        }
    }

    /** [html] with its layout tables unwrapped; unchanged when it has none. */
    fun unwrap(html: String): String {
        if (!html.contains("<table", ignoreCase = true)) return html
        val skipped = CoursewareText.SkippedRanges(html)
        val reader = Reader()
        CoursewareText.TAG.findAll(html).filterNot(skipped::contains).forEach(reader::read)
        val rewrites = reader.rewrites
        return if (rewrites.isEmpty()) html else rewrite(html, rewrites.sortedBy { it.range.first })
    }

    /** One pass over the tags of a text block, collecting the tags of its layout tables. */
    private class Reader {
        val rewrites = ArrayList<MatchResult>()
        private var table: Candidate? = null
        private var depth = 0

        fun read(tag: MatchResult) {
            val closing = tag.groupValues[1].isNotEmpty()
            val name = tag.groupValues[2].lowercase()
            when {
                name == "table" && !closing -> open(tag)
                name == "table" -> close(tag)
                name == "img" && depth > 0 -> table?.image = true
                name in STRUCTURE && depth == 1 -> table?.structure(tag, name, closing)
            }
        }

        private fun open(tag: MatchResult) {
            depth++
            if (depth == 1) {
                table = Candidate().also { it.tags += tag }
            } else {
                table?.nested = true
            }
        }

        private fun close(tag: MatchResult) {
            if (depth == 0) return
            depth--
            if (depth > 0) return
            table?.takeIf { it.isLayout }?.let { rewrites += it.tags + tag }
            table = null
        }
    }

    private fun rewrite(html: String, tags: List<MatchResult>): String {
        val out = StringBuilder(html.length)
        var cursor = 0
        tags.forEach { tag ->
            out.append(html, cursor, tag.range.first)
            if (tag.groupValues[2].equals("td", ignoreCase = true)) {
                out.append(if (tag.groupValues[1].isEmpty()) "<div>" else "</div>")
            }
            cursor = tag.range.last + 1
        }
        out.append(html, cursor, html.length)
        return out.toString()
    }
}
