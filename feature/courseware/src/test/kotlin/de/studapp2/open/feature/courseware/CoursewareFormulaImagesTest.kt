// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.app.Application
import android.graphics.Bitmap
import de.studapp2.open.core.domain.courseware.CoursewareFormula
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Typesets on the JVM with the real fonts; what cannot be typeset keeps its LaTeX. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class)
class CoursewareFormulaImagesTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun render(latex: String, isDisplay: Boolean = false) =
        CoursewareFormulaImages.render(CoursewareFormula(latex, isDisplay), context, COLOR, FONT_PX)

    @Test
    fun `usual formulas are drawn in the text colour`() {
        FORMULAS.forEach { latex ->
            val picture = render(latex, isDisplay = true)
            assertNotNull(latex, picture)
            assertTrue(latex, pixels(picture!!.bitmap).any { it == COLOR })
        }
    }

    @Test
    fun `a fraction reaches below the baseline, a letter does not`() {
        assertEquals(0.35f, render("\\frac{a}{b}")!!.depth, 0.15f)
        assertEquals(0f, render("x")!!.depth, 0.1f)
        assertTrue(render("\\sum_{i=1}^n i", true)!!.bitmap.height > render("\\sum_{i=1}^n i")!!.bitmap.height)
    }

    @Test
    fun `the branches of a case distinction keep their distance`() {
        val cases = render("\\begin{cases} a & b \\end{cases}")!!.width
        assertTrue(cases > render("\\begin{matrix} a & b \\end{matrix}")!!.width + 0.5f)
    }

    @Test
    fun `what cannot or must not be typeset is refused, and leaves no trace`() {
        listOf(
            "\\unbekannt{a}",
            "\\newcommand{\\x}{y}",
            "\\renewcommand{\\frac}[2]{y}",
            "\\includegraphics{/etc/hosts}",
            "\\rule{9999em}{9999em}",
            "{".repeat(500) + "a" + "}".repeat(500),
        ).forEach { assertNull(it.take(40), render(it)) }
        assertNotNull(render("\\frac{a}{b}"))
    }

    @Test
    fun `the picture stands in the text with its LaTeX as description`() {
        val kept = """<span class="math-tex">\(\unbekannt\)</span>"""
        val html = """<p>Mit <span class="math-tex">\(a &lt; \sqrt{b}\)</span> und $kept</p>"""
        val typeset = runBlocking { CoursewareFormulaImages.typeset(html, context, COLOR, FONT_PX) }
        val start = """<p>Mit <img class="studapp-formula" alt="a &lt; \sqrt{b}" style=""""
        assertTrue(typeset, typeset.startsWith(start))
        assertTrue(typeset.contains("src=\"data:image/png;base64,"))
        assertTrue(typeset.endsWith("> und $kept</p>"))
        assertEquals(1, typeset.split("<img").size - 1)
    }

    private fun pixels(bitmap: Bitmap): IntArray =
        IntArray(bitmap.width * bitmap.height).also {
            bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }

    private companion object {
        const val COLOR = 0xFF203040.toInt()
        const val FONT_PX = 48f
        val FORMULAS = listOf(
            "x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}",
            "\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}",
            "\\int_{-\\infty}^{\\infty} e^{-x^2}\\,dx = \\sqrt{\\pi}",
            "A = \\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}",
            "f(x) = \\begin{cases} x & x \\geq 0 \\\\ -x & \\text{sonst} \\end{cases}",
            "\\forall \\varepsilon > 0\\ \\exists \\delta \\in \\mathbb{R} : \\left|x\\right| < \\delta",
            "\\begin{align} a &= b + c \\\\ d &= e \\end{align}",
            "\\vec{F} = m \\cdot \\dot{\\vec{v}} \\Rightarrow \\lim_{t \\to 0} \\alpha",
        )
    }
}
