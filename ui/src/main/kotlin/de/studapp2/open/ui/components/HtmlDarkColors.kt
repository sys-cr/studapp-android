// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.pow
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
 * and contains no raw `"`. Same rules as the iOS `HtmlDarkColors`.
 */
object HtmlDarkColors {
    /** Background of the page the HTML is shown on. */
    val PAGE = Rgb(0.11, 0.11, 0.12)

    /** Default text colour on that page. */
    val TEXT = Rgb(1.0, 1.0, 1.0)

    /** Contrast both kinds of colour must reach. */
    const val MINIMUM_CONTRAST = 4.5

    private const val STEP = 0.1
    private const val STYLE = "style=\""

    /** [html] with its inline text and background colours readable on [PAGE]. */
    fun adapted(html: String): String {
        if (STYLE !in html) return html
        val output = StringBuilder(html.length)
        var cursor = 0
        var start = html.indexOf(STYLE)
        var end = if (start < 0) -1 else html.indexOf('"', start + STYLE.length)
        while (end >= 0) {
            val valueStart = start + STYLE.length
            output.append(html, cursor, valueStart)
            output.append(adaptedDeclarations(html.substring(valueStart, end)))
            cursor = end
            start = html.indexOf(STYLE, cursor)
            end = if (start < 0) -1 else html.indexOf('"', start + STYLE.length)
        }
        output.append(html, cursor, html.length)
        return output.toString()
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
        while (flipped.contrastRatio(PAGE) < MINIMUM_CONTRAST) flipped = flipped.mixed(TEXT, STEP)
        return flipped
    }

    /** A background colour on which [TEXT] stays readable. */
    fun background(color: Rgb): Rgb {
        if (color.contrastRatio(TEXT) >= MINIMUM_CONTRAST) return color
        var flipped = color.withInvertedLightness()
        while (flipped.contrastRatio(TEXT) < MINIMUM_CONTRAST) flipped = flipped.mixed(Rgb(0.0, 0.0, 0.0), STEP)
        return flipped
    }
}

/** An sRGB colour with channels in `0..1`. */
data class Rgb(val r: Double, val g: Double, val b: Double) {
    /** Relative luminance per WCAG 2.2. */
    val relativeLuminance: Double
        get() = LUMA_R * linear(r) + LUMA_G * linear(g) + LUMA_B * linear(b)

    /** WCAG 2.2 contrast ratio, always at least 1. */
    fun contrastRatio(other: Rgb): Double {
        val lighter = maxOf(relativeLuminance, other.relativeLuminance)
        val darker = minOf(relativeLuminance, other.relativeLuminance)
        return (lighter + FLARE) / (darker + FLARE)
    }

    /** Linear mix towards [target]; [fraction] 0 keeps this colour, 1 gives [target]. */
    fun mixed(target: Rgb, fraction: Double): Rgb =
        Rgb(r + (target.r - r) * fraction, g + (target.g - g) * fraction, b + (target.b - b) * fraction)

    /** The same hue and saturation with the HSL lightness turned around. */
    fun withInvertedLightness(): Rgb {
        val high = maxOf(r, g, b)
        val low = minOf(r, g, b)
        val lightness = (high + low) / 2
        if (high == low) return Rgb(1 - lightness, 1 - lightness, 1 - lightness)
        val delta = high - low
        val saturation = delta / (1 - abs(2 * lightness - 1))
        val sector = when (high) {
            r -> ((g - b) / delta).mod(SECTORS)
            g -> (b - r) / delta + 2
            else -> (r - g) / delta + 4
        }
        return fromHsl((sector * DEGREES_PER_SECTOR + FULL_TURN).mod(FULL_TURN), saturation, 1 - lightness)
    }

    private companion object {
        const val LUMA_R = 0.2126
        const val LUMA_G = 0.7152
        const val LUMA_B = 0.0722
        const val FLARE = 0.05
        const val SECTORS = 6.0
        const val DEGREES_PER_SECTOR = 60.0
        const val FULL_TURN = 360.0

        fun linear(channel: Double): Double =
            if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

        fun fromHsl(hue: Double, saturation: Double, lightness: Double): Rgb {
            val chroma = (1 - abs(2 * lightness - 1)) * saturation
            val section = hue / DEGREES_PER_SECTOR
            val second = chroma * (1 - abs(section.mod(2.0) - 1))
            val (r, g, b) = when {
                section < 1 -> Triple(chroma, second, 0.0)
                section < 2 -> Triple(second, chroma, 0.0)
                section < 3 -> Triple(0.0, chroma, second)
                section < 4 -> Triple(0.0, second, chroma)
                section < 5 -> Triple(second, 0.0, chroma)
                else -> Triple(chroma, 0.0, second)
            }
            val offset = lightness - chroma / 2
            fun channel(value: Double) = (value + offset).coerceIn(0.0, 1.0)
            return Rgb(channel(r), channel(g), channel(b))
        }
    }
}

/** A CSS colour value of the forms `#rgb`, `#rrggbb`, `rgb()` and `rgba()`; [alpha] is kept as written. */
data class CssColor(val rgb: Rgb, val alpha: String?) {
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
        private const val HEX = 16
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
            val value = hex.takeIf { it.length == 6 }?.toIntOrNull(HEX) ?: return null
            fun channel(shift: Int) = (value shr shift and 0xFF) / MAX
            return CssColor(Rgb(channel(16), channel(8), channel(0)), null)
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
        val white = Rgb(1.0, 1.0, 1.0)
        val black = Rgb(0.0, 0.0, 0.0)
        val text = if (rgb.contrastRatio(white) >= rgb.contrastRatio(black)) Color.White else Color.Black
        return rgb.compose() to text
    }

    /** [hex] as it is, or [fallback] when it is no colour. */
    fun plain(hex: String, fallback: Color = Color.Unspecified): Color = CssColor.parse(hex)?.rgb?.compose() ?: fallback

    private fun Rgb.compose(): Color = Color(r.toFloat(), g.toFloat(), b.toFloat())
}
