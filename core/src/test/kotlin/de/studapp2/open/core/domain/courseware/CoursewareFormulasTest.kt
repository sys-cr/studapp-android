// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CoursewareFormulasTest {
    private val found = mutableListOf<CoursewareFormula>()

    private fun replace(html: String): String = CoursewareFormulas.replace(html) {
        found += it
        "[" + it.latex + "]"
    }

    @Test
    fun `inline and display formulas are found, references resolved`() {
        val html = """<p>Es gilt <span class="math-tex">\(a &lt; b &amp;&nbsp;c\)</span> und """ +
            """<span class="math-tex">\[ x^2 \]</span><span class="math-tex">${"$$"}y${"$$"}</span></p>"""
        assertEquals(
            "<p>Es gilt [a < b & c] und <span class=\"studapp-formula-display\">[x^2]</span>" +
                "<span class=\"studapp-formula-display\">[y]</span></p>",
            replace(html),
        )
        assertEquals(listOf(false, true, true), found.map { it.isDisplay })
    }

    @Test
    fun `what the editor writes survives the sanitizer`() {
        val rich = CoursewareText.parse("""<p><span class="math-tex">\(\frac{a}{b}\)</span></p>""", emptySet())
        assertEquals("<p>[\\frac{a}{b}]</p>", replace(rich.html))
    }

    @Test
    fun `everything that is no plain formula stays as it is`() {
        listOf(
            """<span>\(a\)</span>""",
            """<span class="math-text">\(a\)</span>""",
            """<span class="math-tex">a</span>""",
            """<span class="math-tex">\(\)</span>""",
            """<span class="math-tex">\(<em>a</em>\)</span>""",
            """<span class="math-tex">\(${"a".repeat(CoursewareFormulas.MAX_LENGTH + 1)}\)</span>""",
        ).forEach { assertEquals(it, replace(it)) }
        assertEquals(emptyList<CoursewareFormula>(), found)
    }

    @Test
    fun `a formula that cannot be typeset keeps its LaTeX`() {
        val html = """<span class="math-tex">\(\foo\)</span>"""
        assertEquals(html, CoursewareFormulas.replace(html) { null })
    }
}
