// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG 2.2 contrast checks for text tokens against every surface they are drawn
 * on, with translucent layers composited over their opaque base – for every
 * colour scheme, both appearances and with increased contrast.
 */
class TextContrastTest {

    @Test
    fun secondaryTextClearsBodyContrastOnEverySurface() {
        ALL_TOKENS.forEach { c -> assertAllAtLeast(BODY_TEXT, c.onSurfaceVariant, surfaces(c)) }
    }

    @Test
    fun tabLabelsClearBodyContrastOnTheBar() {
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(BODY_TEXT, c.onBackground, tabBar(c))
            assertAllAtLeast(BODY_TEXT, c.onSurfaceVariant, tabBar(c))
        }
    }

    @Test
    fun primaryTextClearsBodyContrastInBothModes() {
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(BODY_TEXT, c.onBackground, surfaces(c))
        }
    }

    @Test
    fun letteringOnCourseTonesClearsBodyContrast() {
        ALL_TOKENS.forEach { c ->
            (c.coursePalette + (0..8).map(c::courseGroupColor)).forEach { tone ->
                assertAllAtLeast(BODY_TEXT, c.onCourseTone(tone), listOf("${c.schemeId} course tone $tone" to tone))
            }
        }
    }

    @Test
    fun glyphOnSoftTileClearsBodyContrastInBothModes() {
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(BODY_TEXT, c.accentOnSoft, listOf("accentSoft tile" to c.accentSoft))
        }
    }

    @Test
    fun whiteTextOnAnOwnChatBubbleClearsBodyContrast() {
        // The bubble a message the user wrote sits on is the accent itself, and
        // its lettering is white. In dark mode that pairing has almost no room
        // to spare, so a change to the accent has to fail here rather than in
        // someone's chat.
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(BODY_TEXT, Color.White, listOf("own chat bubble" to c.accent))
        }
    }

    @Test
    fun aChatKindTagClearsBodyContrastOnItsSoftWash() {
        // The kind of a channel is carried by icon, colour and word at once. The
        // word stays in the text colour on a 14 % wash of the kind's colour,
        // because the colour itself would not clear the minimum as lettering.
        ALL_TOKENS.forEach { c ->
            val washes = listOf(c.accent, c.info, c.warning, c.success).map { tint ->
                "chat kind tag on $tint" to tint.copy(alpha = CHAT_TAG_ALPHA).over(c.backgroundSecondary)
            }
            assertAllAtLeast(BODY_TEXT, c.onBackground, washes)
        }
    }

    @Test
    fun accentLetteringClearsBodyContrastOnEverySurface() {
        // Page, card and the soft tint – the surfaces accent wording sits on (as on iOS).
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(
                BODY_TEXT,
                c.accentOnSoft,
                listOf("page" to c.background, "card" to c.backgroundSecondary, "soft" to c.accentSoft),
            )
        }
    }

    @Test
    fun letteringOnMaterialPrimaryClearsBodyContrast() {
        // Material fills with its primary (the text role) and writes onPrimary on it.
        ALL_TOKENS.forEach { c ->
            val onPrimary = if (c.isDark) c.background else Color.White
            assertAllAtLeast(BODY_TEXT, onPrimary, listOf("${c.schemeId} primary" to c.accentOnSoft))
        }
    }

    @Test
    fun theUnreadBadgeClearsBodyContrast() {
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(BODY_TEXT, Color.White, listOf("unread badge" to c.accent))
        }
    }

    @Test
    fun errorWordingClearsBodyContrastOnEverySurface() {
        // The signal red is made to be seen as a shape and reaches only 2,8:1 as
        // lettering on a card; anything written in it uses the text-grade token.
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(BODY_TEXT, c.dangerOnSurface, surfaces(c))
        }
    }

    @Test
    fun theErrorIconClearsTheNonTextMinimum() {
        ALL_TOKENS.forEach { c ->
            assertAllAtLeast(
                NON_TEXT,
                c.danger,
                listOf("page" to c.background, "card" to c.backgroundSecondary),
            )
        }
    }

    @Test
    fun textOnATintedWashStaysNeutralAndReadable() {
        // A pill that writes its own colour onto a wash of that colour is a far
        // tighter pairing than the same wording on the page - it is what made
        // the iOS status pills unreadable in light mode. This app never does
        // that: every tinted surface carries neutral lettering. The test holds
        // it to that, so a later "just tint the label too" fails here.
        ALL_TOKENS.forEach { c ->
            val washes = TINTED_WASHES.flatMap { (tint, alpha) ->
                listOf(c.background, c.backgroundSecondary).map { base ->
                    "${tint(c)} at $alpha over $base" to tint(c).copy(alpha = alpha).over(base)
                }
            }
            assertAllAtLeast(BODY_TEXT, c.onBackground, washes)
            assertAllAtLeast(BODY_TEXT, c.onSurfaceVariant, washes)
        }
    }

    @Test
    fun contrastFormulaMatchesKnownReferencePairs() {
        assertTrue(contrast(Color.Black, Color.White) in 20.99..21.01)
        // #767676 on white is the classic 4.54:1 reference.
        assertTrue(contrast(Color(0xFF767676), Color.White) in 4.53..4.55)
    }

    private fun surfaces(c: StudAppColors): List<Pair<String, Color>> = listOf(
        "background" to c.background,
        "surfaceVariant" to c.backgroundSecondary,
        "backgroundTertiary" to c.backgroundTertiary,
        "accentSoft" to c.accentSoft,
    )

    /** The tab bar sits on a wash of the scheme's band. */
    private fun tabBar(c: StudAppColors): List<Pair<String, Color>> {
        val stops = c.band.mapIndexed { i, colour -> i.toFloat() / (c.band.size - 1) to colour }
        val alpha = StudAppGradient.TAB_BAR_AURORA_ALPHA
        return sample(stops).map { "${c.schemeId} tab bar" to it.copy(alpha = alpha).over(c.background) }
    }

    private fun assertAllAtLeast(minimum: Double, text: Color, surfaces: List<Pair<String, Color>>) {
        val (name, worst) = surfaces.minBy { contrast(text, it.second) }
        val ratio = contrast(text, worst)
        assertTrue(ratio >= minimum, "text $text on $name $worst is ${"%.2f".format(ratio)}:1, needs $minimum:1")
    }

    private companion object {
        const val BODY_TEXT = 4.5

        /** Tokens of every scheme – built-ins and schools with awkward accents – in every appearance. */
        val ALL_TOKENS: List<StudAppColors> = (
            StudAppColorScheme.BUILT_IN +
                listOf("#00509B", "#C8D317", "#101010", "#FFFFFF").mapNotNull(StudAppColorScheme::location)
            ).flatMap { scheme ->
            listOf(false, true).flatMap { dark ->
                listOf(false, true).map { high -> StudAppColors.of(scheme, dark, high) }
            }
        }

        /** WCAG minimum for icons and other non-text graphics. */
        const val NON_TEXT = 3.0

        /** Wash strength behind the kind tag of a chat channel. */
        const val CHAT_TAG_ALPHA = 0.14f

        /** Every tinted surface the app draws lettering on, with its strength. */
        val TINTED_WASHES: List<Pair<(StudAppColors) -> Color, Float>> = listOf(
            { c: StudAppColors -> c.accent } to 0.10f,
            { c: StudAppColors -> c.accent } to 0.12f,
            { c: StudAppColors -> c.warning } to 0.10f,
        )
        const val STEPS_PER_SEGMENT = 20

        /**
         * Points along a gradient, interpolated both unpremultiplied (Android's
         * default) and premultiplied, so either renderer behaviour is covered.
         */
        fun sample(stops: List<Pair<Float, Color>>): List<Color> = stops.zipWithNext().flatMap { (a, b) ->
            (0..STEPS_PER_SEGMENT).flatMap { step ->
                val t = step.toFloat() / STEPS_PER_SEGMENT
                listOf(lerpUnpremul(a.second, b.second, t), lerpPremul(a.second, b.second, t))
            }
        }

        fun mix(x: Float, y: Float, t: Float) = x + (y - x) * t

        fun lerpUnpremul(a: Color, b: Color, t: Float) = Color(
            mix(a.red, b.red, t),
            mix(a.green, b.green, t),
            mix(a.blue, b.blue, t),
            mix(a.alpha, b.alpha, t),
        )

        fun lerpPremul(a: Color, b: Color, t: Float): Color {
            val alpha = mix(a.alpha, b.alpha, t)
            if (alpha == 0f) return Color.Transparent
            fun ch(x: Float, y: Float) = mix(x * a.alpha, y * b.alpha, t) / alpha
            return Color(ch(a.red, b.red), ch(a.green, b.green), ch(a.blue, b.blue), alpha)
        }

        /** Source-over compositing of a translucent colour onto an opaque base. */
        fun Color.over(base: Color): Color = Color(
            mix(base.red, red, alpha),
            mix(base.green, green, alpha),
            mix(base.blue, blue, alpha),
        )

        fun channel(c: Float): Double = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

        fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

        fun contrast(a: Color, b: Color): Double {
            val la = luminance(a)
            val lb = luminance(b)
            return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
        }
    }
}
