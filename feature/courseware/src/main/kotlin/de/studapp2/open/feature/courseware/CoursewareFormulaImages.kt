// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import de.studapp2.open.core.domain.courseware.CoursewareFormula
import de.studapp2.open.core.domain.courseware.CoursewareFormulas
import de.studapp2.open.core.domain.courseware.CoursewareText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.scilab.forge.jlatexmath.TeXConstants
import org.scilab.forge.jlatexmath.TeXFormula
import org.scilab.forge.jlatexmath.TeXIcon
import ru.noties.jlatexmath.JLatexMathAndroid
import ru.noties.jlatexmath.awt.AndroidGraphics2D
import ru.noties.jlatexmath.awt.Color
import ru.noties.jlatexmath.awt.Insets
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.ceil

/**
 * Typesets the formulas of a text on the device and puts them into its HTML
 * as pictures, the only thing the locked-down web view shows. Size and
 * baseline are given in `em`, so a formula sits in its line at every type
 * size; its LaTeX is the picture's description.
 *
 * Authors' LaTeX is untrusted: commands that define others or read files
 * would outlive the formula in the library's global tables, and are not
 * typeset; nor is what nests too deep or draws too large.
 */
internal object CoursewareFormulaImages {
    /** Most pixels one picture may have. */
    private const val MAX_PIXELS = 4_000_000L
    private const val MAX_NESTING = 60
    private const val MARGIN_EM = 0.15f

    /** The formula font is small for its size; this matches its letters to the text. */
    private const val FORMULA_SCALE = 1.1f
    private const val PNG_QUALITY = 100
    private val REFUSED = Regex("""\\(re)?new(command|environment)|\\(Declare|jlm|include|def|magnification)""")

    private val CASES = Regex("""\\begin\{cases}.*?\\end\{cases}""", RegexOption.DOT_MATCHES_ALL)
    private val COLUMN = Regex("""(?<!\\)&""")

    /** [html] with its formulas typeset in [color], [fontPx] pixels to the `em`. */
    suspend fun typeset(html: String, context: Context, color: Int, fontPx: Float): String {
        if (!CoursewareFormulas.mayContain(html)) return html
        return withContext(Dispatchers.Default) {
            CoursewareFormulas.replace(html) { formula ->
                render(formula, context, color, fontPx)?.let { imageTag(it, formula) }
            }
        }
    }

    /**
     * A drawn formula, measured in `em`: [width] with the [margin] on every
     * side, [depth] is how far the formula reaches below the baseline.
     */
    class Picture(val bitmap: Bitmap, val width: Float, val depth: Float, val margin: Float)

    /**
     * Draws [formula], or returns `null` when it cannot be typeset. One at a
     * time: the library keeps its fonts and symbols in unguarded static state.
     */
    @Synchronized
    fun render(formula: CoursewareFormula, context: Context, color: Int, fontPx: Float): Picture? {
        if (REFUSED.containsMatchIn(formula.latex) || nesting(formula.latex) > MAX_NESTING) return null
        JLatexMathAndroid.init(context)
        return runCatching { draw(formula, color, fontPx) }.getOrNull()
    }

    private fun draw(formula: CoursewareFormula, color: Int, fontPx: Float): Picture? {
        val icon: TeXIcon = TeXFormula(spacedCases(formula.latex)).TeXIconBuilder()
            .setStyle(if (formula.isDisplay) TeXConstants.STYLE_DISPLAY else TeXConstants.STYLE_TEXT)
            .setSize(fontPx * FORMULA_SCALE)
            .setFGColor(Color(color))
            .setTrueValues(true)
            .build()
        // Some signs reach beyond the measured box.
        val margin = ceil(MARGIN_EM * fontPx).toInt()
        icon.setInsets(Insets(margin, margin, margin, margin), true)
        val width = icon.iconWidth
        val height = icon.iconHeight
        if (width <= 0 || height <= 0 || width.toLong() * height > MAX_PIXELS) return null
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        icon.paintIcon(null, AndroidGraphics2D().apply { setCanvas(Canvas(bitmap)) }, 0, 0)
        return Picture(bitmap, width / fontPx, (icon.iconDepth - margin) / fontPx, margin / fontPx)
    }

    /** The library sets the columns of `cases` without the space LaTeX puts between them. */
    private fun spacedCases(latex: String): String = CASES.replace(latex) { match ->
        COLUMN.replace(match.value) { "&\\quad " }
    }

    private fun nesting(latex: String): Int {
        var depth = 0
        var deepest = 0
        for (character in latex) {
            if (character == '{') {
                depth++
            } else if (character == '}') {
                depth--
            }
            deepest = maxOf(deepest, depth)
        }
        return deepest
    }

    private fun imageTag(picture: Picture, formula: CoursewareFormula): String {
        val bytes = ByteArrayOutputStream()
            .also { picture.bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
            .toByteArray()
        // The margin is taken back, so it neither widens the gaps nor the line.
        val style = "width:%.3fem;vertical-align:%.3fem;margin:%.3fem"
            .format(Locale.ROOT, picture.width, -picture.depth, -picture.margin)
        return "<img class=\"studapp-formula\" alt=\"${CoursewareText.escape(formula.latex)}\" style=\"$style\" " +
            "src=\"data:image/png;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}\">"
    }
}
