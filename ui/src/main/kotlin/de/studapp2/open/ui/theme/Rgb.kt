// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * An sRGB colour with channels in 0…1, for the colour-scheme derivation and
 * authors' colours: mixing, WCAG 2.2 contrast and contrast-driven stepping.
 */
internal data class Rgb(val r: Double, val g: Double, val b: Double) {

    /** As `0xRRGGBB`, rounded to 8 bits per channel. */
    val hex: Int
        get() = byte(r) shl 16 or (byte(g) shl 8) or byte(b)

    /** The same colour after 8-bit rounding, so a check sees what is stored. */
    val quantised: Rgb
        get() = fromHex(hex)

    /** Relative luminance per WCAG 2.2. */
    val relativeLuminance: Double
        get() = 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)

    /** Linear mix with [target]; [fraction] 0 keeps this colour, 1 gives [target]. */
    fun mixed(with: Rgb, fraction: Double): Rgb {
        val f = fraction.coerceIn(0.0, 1.0)
        return Rgb(r + (with.r - r) * f, g + (with.g - g) * f, b + (with.b - b) * f)
    }

    /** Mix with white. */
    fun lightened(by: Double) = mixed(WHITE, by)

    /** Mix with black. */
    fun darkened(by: Double) = mixed(BLACK, by)

    /** The same hue and saturation with the HSL lightness turned around. */
    fun withInvertedLightness(): Rgb {
        // Lightness is the middle of the highest and lowest channel; hue and
        // saturation stay when all three channels move by the same amount.
        val shift = 1 - max(r, max(g, b)) - min(r, min(g, b))
        fun moved(channel: Double) = (channel + shift).coerceIn(0.0, 1.0)
        return Rgb(moved(r), moved(g), moved(b))
    }

    /** WCAG 2.2 contrast ratio, always ≥ 1. */
    fun contrastRatio(against: Rgb): Double {
        val l1 = relativeLuminance
        val l2 = against.relativeLuminance
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    /** Lowest contrast against any of [surfaces]. */
    fun minimumContrast(on: List<Rgb>): Double = on.minOfOrNull { contrastRatio(it) } ?: 1.0

    /** Moves toward [target] in 1 % steps until [goal] holds (or [target] is reached). */
    fun stepped(toward: Rgb, goal: (Rgb) -> Boolean): Rgb {
        for (step in 0..100) {
            val candidate = mixed(toward, step / 100.0).quantised
            if (goal(candidate)) return candidate
        }
        return toward
    }

    /** The lightest mix with white for which [condition] still holds. */
    fun lightest(condition: (Rgb) -> Boolean): Rgb {
        var best = quantised
        for (step in 1..100) {
            val candidate = mixed(WHITE, step / 100.0).quantised
            if (!condition(candidate)) break
            best = candidate
        }
        return best
    }

    /** Hue in degrees, saturation and brightness in 0…1. */
    fun hsb(): Triple<Double, Double, Double> {
        val maximum = max(r, max(g, b))
        val delta = maximum - min(r, min(g, b))
        val hue = when {
            delta <= 0 -> 0.0
            maximum == r -> 60 * (((g - b) / delta) % 6)
            maximum == g -> 60 * ((b - r) / delta + 2)
            else -> 60 * ((r - g) / delta + 4)
        }
        return Triple((hue + 360) % 360, if (maximum == 0.0) 0.0 else delta / maximum, maximum)
    }

    companion object {
        val WHITE = Rgb(1.0, 1.0, 1.0)
        val BLACK = Rgb(0.0, 0.0, 0.0)

        /** From `0xRRGGBB`. */
        fun fromHex(hex: Int) = Rgb(
            ((hex shr 16) and 0xFF) / 255.0,
            ((hex shr 8) and 0xFF) / 255.0,
            (hex and 0xFF) / 255.0,
        )

        /** From `#RRGGBB` or `RRGGBB`; `null` for anything else. */
        fun parse(value: String?): Rgb? {
            val digits = value?.trim()?.removePrefix("#") ?: return null
            if (digits.length != 6 || !digits.all { it in '0'..'9' || it.lowercaseChar() in 'a'..'f' }) return null
            return digits.toIntOrNull(16)?.let(::fromHex)
        }

        /** From hue in degrees, saturation and brightness in 0…1. */
        fun fromHsb(hue: Double, saturation: Double, brightness: Double): Rgb {
            val h = ((hue % 360) + 360) % 360
            val chroma = brightness * saturation
            val secondary = chroma * (1 - abs((h / 60) % 2 - 1))
            val offset = brightness - chroma
            val (red, green, blue) = when ((h / 60).toInt()) {
                0 -> Triple(chroma, secondary, 0.0)
                1 -> Triple(secondary, chroma, 0.0)
                2 -> Triple(0.0, chroma, secondary)
                3 -> Triple(0.0, secondary, chroma)
                4 -> Triple(secondary, 0.0, chroma)
                else -> Triple(chroma, 0.0, secondary)
            }
            return Rgb(red + offset, green + offset, blue + offset)
        }

        private fun byte(value: Double) = (value.coerceIn(0.0, 1.0) * 255).roundToInt()

        private fun linear(channel: Double): Double {
            if (channel <= 0.03928) return channel / 12.92
            return ((channel + 0.055) / 1.055).pow(2.4)
        }
    }
}
