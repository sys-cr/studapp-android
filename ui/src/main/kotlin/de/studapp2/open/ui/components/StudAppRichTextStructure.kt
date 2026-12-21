// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.graphics.Typeface
import android.text.Editable
import android.text.Html
import android.text.Spanned
import android.text.style.StyleSpan
import org.xml.sax.XMLReader

/** Prefix the renderer gives list and table tags so the framework parser hands them to [StructureTagHandler]. */
internal const val STRUCTURE_PREFIX = "studapp-"

/** The list and table tags, opening or closing, up to the end of the tag name. */
internal val STRUCTURE_TAG = Regex(
    "<(/?)\\s*(ul|ol|li|table|thead|tbody|tfoot|tr|td|th|caption)(?=[\\s>/])",
    RegexOption.IGNORE_CASE,
)

/**
 * Turns lists and tables into plain text structure: a bullet or a number in
 * front of each item (nested lists indented, from the fourth level on no
 * further), one line per table row with the cells separated, header cells
 * bold. It only ever inserts fixed characters and a bold style; the text
 * itself stays what the parser read.
 */
internal class StructureTagHandler : Html.TagHandler {
    private class ListLevel(val ordered: Boolean, var count: Int = 0)

    private val lists = ArrayDeque<ListLevel>()
    private var cell = 0
    private val headerStarts = ArrayDeque<Int>()

    override fun handleTag(opening: Boolean, tag: String, output: Editable, xmlReader: XMLReader?) {
        if (!tag.startsWith(STRUCTURE_PREFIX, ignoreCase = true)) return
        when (tag.substring(STRUCTURE_PREFIX.length).lowercase()) {
            "ul", "ol" -> list(opening, tag.endsWith("ol", ignoreCase = true), output)
            "li" -> if (opening) item(output) else newLine(output)
            "tr" -> {
                newLine(output)
                cell = 0
            }
            "td" -> if (opening) cellStart(output)
            "th" -> header(opening, output)
            else -> newLine(output)
        }
    }

    private fun list(opening: Boolean, ordered: Boolean, output: Editable) {
        newLine(output)
        if (opening) lists.addLast(ListLevel(ordered)) else lists.removeLastOrNull()
    }

    private fun item(output: Editable) {
        newLine(output)
        val level = lists.lastOrNull() ?: ListLevel(ordered = false).also { lists.addLast(it) }
        repeat((lists.size - 1).coerceIn(0, MAX_INDENT)) { output.append(INDENT) }
        level.count++
        output.append(if (level.ordered) "${level.count}. " else BULLET)
    }

    private fun cellStart(output: Editable) {
        if (cell > 0) output.append(CELL_SEPARATOR)
        cell++
    }

    private fun header(opening: Boolean, output: Editable) {
        if (opening) {
            cellStart(output)
            headerStarts.addLast(output.length)
        } else {
            val start = headerStarts.removeLastOrNull() ?: return
            if (output.length > start) {
                output.setSpan(StyleSpan(Typeface.BOLD), start, output.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    private fun newLine(output: Editable) {
        if (output.isNotEmpty() && output.last() != '\n') output.append('\n')
    }

    private companion object {
        const val BULLET = "• "
        const val INDENT = " "
        const val CELL_SEPARATOR = " · "
        const val MAX_INDENT = 3
    }
}
