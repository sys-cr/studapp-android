// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

/** A formula of a text block: its LaTeX without the delimiters. */
data class CoursewareFormula(val latex: String, val isDisplay: Boolean)

/**
 * Finds the formulas Stud.IP's editor writes into a text:
 * `<span class="math-tex">\(…\)</span>` within a line, `\[…\]` or `$$…$$`
 * on a line of its own.
 *
 * Works on the canonical output of `HtmlBodySanitizer`. A formula with nested
 * markup, without delimiters or beyond [MAX_LENGTH] stays as it is, and so
 * does one that cannot be typeset: the person then reads its LaTeX.
 *
 * Same rules as the iOS `CoursewareFormula`.
 */
object CoursewareFormulas {
    /** Longest LaTeX that is typeset. */
    const val MAX_LENGTH = 4_000

    /** Class of the box around a formula on its own line; it scrolls sideways when too wide. */
    const val DISPLAY_CLASS = "studapp-formula-display"

    private val SPAN = Regex("""<span\b[^<>]*\bclass="([^"<>]*)"[^<>]*>([^<]*)</span>""")
    private val DELIMITERS = listOf(
        Triple("\\(", "\\)", false),
        Triple("\\[", "\\]", true),
        Triple("$$", "$$", true),
    )

    /** Whether [html] may hold a formula. */
    fun mayContain(html: String): Boolean = "math-tex" in html

    /** [html] with each formula replaced by what [typeset] makes of it; `null` keeps the LaTeX. */
    fun replace(html: String, typeset: (CoursewareFormula) -> String?): String {
        if (!mayContain(html)) return html
        return SPAN.replace(html) { match ->
            val (classes, content) = match.destructured
            formula(content).takeIf { "math-tex" in classes.split(' ') }?.let { formula ->
                val markup = typeset(formula) ?: return@let null
                if (formula.isDisplay) "<span class=\"$DISPLAY_CLASS\">$markup</span>" else markup
            } ?: match.value
        }
    }

    private fun formula(content: String): CoursewareFormula? {
        val text = CoursewareText.decodeEntities(content).replace('\u00A0', ' ').trim()
        val (open, close, isDisplay) = DELIMITERS.firstOrNull { (open, close) ->
            text.length >= open.length + close.length && text.startsWith(open) && text.endsWith(close)
        } ?: return null
        val latex = text.substring(open.length, text.length - close.length).trim()
        return CoursewareFormula(latex, isDisplay).takeIf { latex.isNotEmpty() && latex.length <= MAX_LENGTH }
    }
}
