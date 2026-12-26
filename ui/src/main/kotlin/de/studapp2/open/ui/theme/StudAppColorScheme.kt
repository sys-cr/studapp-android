// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

/**
 * A colour scheme of the app: the accent in every role the UI uses it in, the
 * band for rims and bars, and nine course tones. The built-in schemes and a
 * school's own scheme share one derivation, so every scheme meets the same
 * contrast rules (checked in `StudAppColorSchemeTest`). Values match the iOS app.
 *
 * @property id Stable identifier, stored as the user's choice.
 * @property fill Filled controls and badges; carries white text.
 * @property text Accent text, glyphs and indicators on page and card surfaces.
 * @property strong Pressed states and emphasis.
 * @property soft Pale tint behind accent glyphs; [text] stays readable on it.
 * @property band Rims, bars and decorative washes – never behind body text.
 * @property palette Nine course tones, indexed by the Stud.IP colour group (0–8).
 */
data class StudAppColorScheme(
    val id: String,
    val fill: Tone,
    val text: Tone,
    val strong: Tone,
    val soft: Tone,
    val band: List<Int>,
    val palette: List<Int>,
) {
    /**
     * One colour role in light and dark appearance, each with a variant for
     * increased contrast. Values are `0xRRGGBB`.
     */
    data class Tone(
        val light: Int,
        val dark: Int,
        val lightHigh: Int = light,
        val darkHigh: Int = dark,
    ) {
        /** The value for an appearance. */
        fun value(dark: Boolean, highContrast: Boolean): Int = when {
            dark && highContrast -> darkHigh
            dark -> this.dark
            highContrast -> lightHigh
            else -> light
        }
    }

    companion object {
        /** Id of the school's own scheme in a user's selection. */
        const val LOCATION_ID = "location"

        /**
         * The scheme to show: the user's choice if it still exists, otherwise
         * the school's scheme when one is delivered, otherwise Aurora.
         */
        fun resolve(selectedId: String?, location: StudAppColorScheme?): StudAppColorScheme {
            if (selectedId == LOCATION_ID && location != null) return location
            BUILT_IN.firstOrNull { it.id == selectedId }?.let { return it }
            return location ?: AURORA
        }

        /** Schemes in picker order: Aurora first, the school's next when delivered. */
        fun choices(location: StudAppColorScheme?): List<StudAppColorScheme> =
            listOf(AURORA) + listOfNotNull(location) + BUILT_IN.filter { it.id != AURORA.id }

        /** Whether text on [tone] reads better in black than in white. */
        fun prefersDarkText(tone: Int): Boolean {
            val luminance = Rgb.fromHex(tone).relativeLuminance
            return (luminance + 0.05) / 0.05 >= 1.05 / (luminance + 0.05)
        }

        /**
         * Builds a scheme from two accent seeds so every role meets the contrast
         * rules: text ≥ 4.5:1 on page and card surfaces, ≥ 7:1 with increased
         * contrast, white on the fill ≥ 4.5:1, text on its soft tint ≥ 4.5:1.
         */
        fun derived(
            id: String,
            accentLight: Int,
            accentDark: Int,
            band: List<Int>,
            palette: List<Int>,
        ): StudAppColorScheme {
            val textLight = Rgb.fromHex(accentLight).stepped(Rgb.BLACK) { it.minimumContrast(Surface.light) >= 4.5 }
            val textDark = Rgb.fromHex(accentDark).stepped(Rgb.WHITE) { it.minimumContrast(Surface.dark) >= 4.5 }
            val fillDark = textLight.lightest { it.contrastRatio(Rgb.WHITE) >= 4.5 }
            val highLight = textLight.stepped(Rgb.BLACK) { it.minimumContrast(Surface.light) >= 7 }
            val highDark = textDark.stepped(Rgb.WHITE) { it.minimumContrast(Surface.dark) >= 7 }
            val softLight = tint(textLight, Rgb.WHITE, listOf(0.12, 0.10, 0.08, 0.06), textLight)
            val softDark = tint(fillDark, Surface.page, listOf(0.18, 0.14, 0.10, 0.06), textDark)
            return StudAppColorScheme(
                id = id,
                fill = Tone(textLight.hex, fillDark.hex, highLight.hex, highLight.hex),
                text = Tone(textLight.hex, textDark.hex, highLight.hex, highDark.hex),
                strong = Tone(textLight.darkened(0.2).hex, textDark.hex),
                soft = Tone(softLight.hex, softDark.hex),
                band = readableBand(band),
                palette = palette,
            )
        }

        /**
         * A school's scheme from its accent colour (`#RRGGBB`); band and course
         * tones are derived from the accent. `null` when the value is not a colour.
         */
        fun location(accentHex: String?): StudAppColorScheme? {
            val base = Rgb.parse(accentHex) ?: return null
            val dark = base.stepped(Rgb.WHITE) { it.minimumContrast(Surface.dark) >= 4.5 }
            return derived(
                id = LOCATION_ID,
                accentLight = base.hex,
                accentDark = dark.hex,
                band = listOf(base.darkened(0.35).hex, base.hex, base.lightened(0.55).hex),
                palette = tones(base),
            )
        }

        /**
         * Moves band stops just far enough that the labels of the tab bar, drawn
         * over a [StudAppGradient.TAB_BAR_AURORA_ALPHA] wash of the band, keep
         * 4.5:1 in both appearances. Stops that already pass stay untouched.
         */
        internal fun readableBand(band: List<Int>): List<Int> = band.map { hex ->
            Rgb.fromHex(hex)
                .stepped(Rgb.WHITE) { readsOnWash(it, dark = false) }
                .stepped(Rgb.BLACK) { readsOnWash(it, dark = true) }
                .hex
        }

        /** 4.6 leaves room for 8-bit rounding in the renderer. */
        private fun readsOnWash(stop: Rgb, dark: Boolean): Boolean {
            val base = if (dark) Surface.page else Rgb.WHITE
            val texts = if (dark) {
                listOf(Rgb.fromHex(0xF2F4F7), Surface.secondaryTextDark)
            } else {
                listOf(Rgb.fromHex(0x11151A), Surface.secondaryTextLight)
            }
            val wash = base.mixed(stop, StudAppGradient.TAB_BAR_AURORA_ALPHA.toDouble()).quantised
            return texts.all { it.contrastRatio(wash) >= 4.6 }
        }

        /**
         * Nine tones in the family of [base]: neighbouring hues at varied depth.
         * Black, white and grey have no hue to vary; they take the tones of "graphite".
         */
        internal fun tones(base: Rgb): List<Int> {
            val (hue, saturation, brightness) = base.hsb()
            if (saturation < NEUTRAL_SATURATION) return NEUTRAL_TONES
            return TONE_STEPS.map { (offset, saturationScale, brightnessScale) ->
                Rgb.fromHsb(
                    hue + offset,
                    minOf(1.0, saturation * saturationScale),
                    (brightness * brightnessScale).coerceIn(0.25, 1.0),
                ).hex
            }
        }

        private val TONE_STEPS = listOf(
            Triple(0.0, 1.0, 1.0), Triple(-14.0, 0.9, 1.1), Triple(14.0, 0.9, 0.85),
            Triple(-26.0, 0.75, 0.95), Triple(26.0, 0.8, 1.05), Triple(0.0, 0.6, 0.7),
            Triple(-8.0, 1.0, 0.75), Triple(8.0, 0.55, 1.15), Triple(0.0, 0.4, 1.2),
        )

        /** The strongest tint of [colour] over [base] on which [foreground] stays ≥ 4.5:1. */
        private fun tint(colour: Rgb, base: Rgb, alphas: List<Double>, foreground: Rgb): Rgb = alphas
            .map { base.mixed(colour, it).quantised }
            .firstOrNull { foreground.contrastRatio(it) >= 4.5 }
            ?: base

        /** Below this saturation a colour reads as grey. */
        private const val NEUTRAL_SATURATION = 0.1

        /** The course tones of "graphite", nine greys that can be told apart. */
        private val NEUTRAL_TONES =
            listOf(0x4A5260, 0x6B7280, 0x374151, 0x8A94A6, 0x556070, 0x2F3A48, 0x7D8796, 0x5E6B7C, 0x9AA3B2)

        // ── Built-in schemes ─────────────────────────────────────────────────

        /** The Stud.App band; accent roles are the long-standing Campus Indigo tokens. */
        val AURORA = StudAppColorScheme(
            id = "aurora",
            fill = Tone(0x5D3DC0, 0x7D5EE8, 0x4928A3, 0x4928A3),
            text = Tone(0x5D3DC0, 0x9F84FF, 0x4928A3, 0xC6B8FA),
            strong = Tone(0x4928A3, 0x9F84FF),
            soft = Tone(0xEFEBFB, 0x1E1735),
            band = listOf(0x2ECDBE, 0x2ECC71, 0x5D3DC0, 0xE91E63, 0xF5B041),
            palette = listOf(0x5D3DC0, 0xE91E63, 0x2ECDBE, 0x2ECC71, 0xF5B041, 0xE74C3C, 0x2980B9, 0x9B3FA8, 0x16A085),
        )

        /** All built-in schemes in picker order. */
        val BUILT_IN: List<StudAppColorScheme> = listOf(
            AURORA,
            // The classic Stud.IP blue, as the web interface wears it.
            derived(
                "studip",
                0x28497C,
                0x8FB2E6,
                listOf(0x1B3560, 0x28497C, 0x7C9FCF),
                listOf(0x28497C, 0x1F6FB5, 0x5C7FB0, 0x3B6EA5, 0x1B3560, 0x7C9FCF, 0x2E7D9A, 0x4A5F8A, 0xA1AEC7),
            ),
            derived(
                "graphite",
                0x3F4652,
                0xC3C9D4,
                listOf(0x2B3038, 0x6B7280, 0xC3C9D4),
                NEUTRAL_TONES,
            ),
            derived(
                "lagoon",
                0x0B6E69,
                0x36E0CF,
                listOf(0x0B4F5E, 0x2ECDBE, 0xA8EDE6),
                listOf(0x0B6E69, 0x1993A6, 0x2A6F97, 0x3FA7A0, 0x0D4C5E, 0x5BA4C4, 0x1B8C6E, 0x264E86, 0x7CC6BE),
            ),
            derived(
                "glacier",
                0x0369A1,
                0x7DD3FC,
                listOf(0x0369A1, 0x22D3EE, 0xA7F3D0),
                listOf(0x0369A1, 0x0EA5E9, 0x38BDF8, 0x22D3EE, 0x14B8A6, 0x34D399, 0x0284C7, 0x7DD3FC, 0xA7F3D0),
            ),
            derived(
                "forest",
                0x2D6A4F,
                0x74D39A,
                listOf(0x1B4332, 0x2ECC71, 0xB7E4C7),
                listOf(0x2D6A4F, 0x40916C, 0x52734D, 0x1B4332, 0x74A57F, 0x6B8E23, 0x3A5A40, 0x588157, 0x95B46A),
            ),
            derived(
                "night",
                0x3B2F80,
                0xA99BFF,
                listOf(0x141A45, 0x5D3DC0, 0xB9A8FF),
                listOf(0x3B2F80, 0x5D3DC0, 0x2E4A8C, 0x6B5CA5, 0x1B1F5E, 0x483D8B, 0x7A6FB8, 0x232C54, 0x8E9AC9),
            ),
            derived(
                "sunset",
                0xA4167A,
                0xFF8FA3,
                listOf(0x5A189A, 0xE91E63, 0xF29E4C),
                listOf(0xA4167A, 0xE91E63, 0xC2185B, 0xE4572E, 0x7B1FA2, 0xD84A6B, 0xF29E4C, 0x9C2767, 0xB5476C),
            ),
            derived(
                "sunrise",
                0xB93A0A,
                0xFFB347,
                listOf(0xC1121F, 0xF3722C, 0xF8961E, 0xFFD166),
                listOf(0xC1121F, 0xE63946, 0xF3722C, 0xF8961E, 0xFFB703, 0xE85D04, 0xD62828, 0xF9844A, 0xFFD166),
            ),
            derived(
                "bonbon",
                0xB8048C,
                0xF29AD8,
                listOf(0xF7B8E4, 0xF039B1, 0xE305AD),
                listOf(0xF29AD8, 0xEE71C3, 0xF658B8, 0xF039B1, 0xE305AD, 0xC70494, 0xF7B8E4, 0xD93DA0, 0xA8037D),
            ),
        )
    }
}

/** Page and card surfaces the scheme rules are checked against. */
internal object Surface {
    val light = listOf(Rgb.fromHex(0xFFFFFF), Rgb.fromHex(0xF2F2F7))
    val dark = listOf(Rgb.fromHex(0x0F1217), Rgb.fromHex(0x1B2129))
    val page = Rgb.fromHex(0x0F1217)
    val secondaryTextLight = Rgb.fromHex(0x595966)
    val secondaryTextDark = Rgb.fromHex(0xB0B4BE)
}
