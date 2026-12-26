// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.ui.graphics.Color
import de.studapp2.open.ui.theme.Rgb
import kotlin.math.roundToInt

/**
 * Stud.IP has no dark mode, so authors pick colours for a white page: dark
 * blue headings, pale table cells. On the app's dark background these would
 * be unreadable, so in dark mode the inline `color` and `background-color`
 * values of sanitized HTML are turned around – the hue stays, the lightness
 * flips – until text reaches 4.5:1 against the page and a background reaches
 * 4.5:1 against the light body text. Colours that already work are left alone.
 *
 * Works on canonical sanitizer output: every attribute value is double-quoted
 * and contains no raw `"` or `>`. Same rules as the iOS `HtmlDarkColors`.
 */
internal object HtmlDarkColors {
    /** Background of the page the HTML is shown on. */
    val PAGE = Rgb(0.11, 0.11, 0.12)

    /** Default text colour on that page. */
    val TEXT = Rgb.WHITE

    /** Contrast both kinds of colour must reach. */
    const val MINIMUM_CONTRAST = 4.5

    private const val STEP = 0.1
    private const val STYLE = "style=\""
    private val TAG = Regex("<[a-zA-Z][^>]*>")
    private val ATTRIBUTE = Regex("([^\\s=\"]+)=\"([^\"]*)\"")

    /** [html] with its inline text and background colours readable on [PAGE]. */
    fun adapted(html: String): String {
        if (STYLE !in html) return html
        return TAG.replace(html) { tag -> adaptedTag(tag.value) }
    }

    /** One opening tag; only its own `style` attribute changes, not a value that reads like one. */
    private fun adaptedTag(tag: String): String {
        if (STYLE !in tag) return tag
        return ATTRIBUTE.replace(tag) { attribute ->
            val (name, value) = attribute.destructured
            if (name.equals("style", ignoreCase = true)) "$name=\"${adaptedDeclarations(value)}\"" else attribute.value
        }
    }

    /** One `style` value with its colour declarations adapted. */
    fun adaptedDeclarations(style: String): String = style.split(';').joinToString(";") { declaration ->
        val colon = declaration.indexOf(':')
        if (colon < 0) return@joinToString declaration
        val property = declaration.substring(0, colon).trim().lowercase()
        val value = declaration.substring(colon + 1).trim()
        val adapted = when (property) {
            "color" -> CssColor.parse(value)?.let { it.with(foreground(it.rgb)).css }
            "background-color", "background" -> CssColor.parse(value)?.let { it.with(background(it.rgb)).css }
            else -> null
        }
        if (adapted == null) declaration else "$property:$adapted"
    }

    /** A text colour readable on [PAGE]. */
    fun foreground(color: Rgb): Rgb {
        if (color.contrastRatio(PAGE) >= MINIMUM_CONTRAST) return color
        var flipped = color.withInvertedLightness()
        while (flipped.contrastRatio(PAGE) < MINIMUM_CONTRAST) flipped = flipped.lightened(STEP)
        return flipped
    }

    /** A background colour on which [TEXT] stays readable. */
    fun background(color: Rgb): Rgb {
        if (color.contrastRatio(TEXT) >= MINIMUM_CONTRAST) return color
        var flipped = color.withInvertedLightness()
        while (flipped.contrastRatio(TEXT) < MINIMUM_CONTRAST) flipped = flipped.darkened(STEP)
        return flipped
    }
}

/** A CSS colour value of the forms `#rgb`, `#rrggbb`, `rgb()` and `rgba()`; [alpha] is kept as written. */
internal data class CssColor(val rgb: Rgb, val alpha: String?) {
    fun with(rgb: Rgb): CssColor = copy(rgb = rgb)

    val css: String
        get() {
            val channels = listOf(rgb.r, rgb.g, rgb.b).map { (it * MAX).roundToInt() }
            return if (alpha != null) {
                "rgba(${channels[0]},${channels[1]},${channels[2]},$alpha)"
            } else {
                channels.joinToString("", "#") { "%02x".format(it) }
            }
        }

    companion object {
        private const val MAX = 255.0
        private val SEPARATORS = Regex("[,\\s/]+")

        fun parse(value: String): CssColor? {
            val lowered = value.lowercase().replace("!important", "").trim()
            return when {
                lowered.startsWith("#") -> parseHex(lowered.drop(1))
                lowered.startsWith("rgb") && lowered.endsWith(")") -> parseFunction(lowered)
                else -> null
            }
        }

        private fun parseHex(digits: String): CssColor? {
            val hex = if (digits.length == 3) digits.map { "$it$it" }.joinToString("") else digits
            return Rgb.parse(hex)?.let { CssColor(it, null) }
        }

        private fun parseFunction(lowered: String): CssColor? {
            val open = lowered.indexOf('(')
            val parts = lowered.substring(open + 1, lowered.length - 1).split(SEPARATORS).filter { it.isNotEmpty() }
            val channels = parts.take(3).mapNotNull { part -> part.toDoubleOrNull()?.takeIf { it in 0.0..MAX } }
            if ((parts.size != 3 && parts.size != 4) || channels.size != 3) return null
            return CssColor(Rgb(channels[0] / MAX, channels[1] / MAX, channels[2] / MAX), parts.getOrNull(3))
        }
    }
}

/** Colours an author picked in Stud.IP, for the native Courseware blocks. Same rules as the iOS `AuthorColor`. */
object AuthorColor {
    /** [hex] as an accent (icon, line, border) on the page: unchanged in light mode, turned around in dark mode. */
    fun onPage(hex: String, dark: Boolean): Color {
        val rgb = CssColor.parse(hex)?.rgb ?: return Color.Unspecified
        return (if (dark) HtmlDarkColors.foreground(rgb) else rgb).compose()
    }

    /** [hex] as a surface, and the text colour (black or white) that reads best on it. */
    fun surface(hex: String): Pair<Color, Color> {
        val rgb = CssColor.parse(hex)?.rgb ?: return Color.Gray to Color.White
        val text = if (rgb.contrastRatio(Rgb.WHITE) >= rgb.contrastRatio(Rgb.BLACK)) Color.White else Color.Black
        return rgb.compose() to text
    }

    /** [hex] as it is, or [fallback] when it is no colour. */
    fun plain(hex: String, fallback: Color = Color.Unspecified): Color = CssColor.parse(hex)?.rgb?.compose() ?: fallback

    private fun Rgb.compose(): Color = Color(r.toFloat(), g.toFloat(), b.toFloat())
}
