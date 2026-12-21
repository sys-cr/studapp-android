// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/**
 * Central design tokens of the app – single source of truth for spacing,
 * radii, colours, gradients and typography scale.
 *
 * Feature modules must not hard-code values. Mirrors the iOS DesignTokens.swift.
 * Colour hex values match the iOS asset catalog (light + dark variants).
 */

// ── Spacing (4-pt grid) ──────────────────────────────────────────────────────

/** Spacing scale on a 4 dp grid. */
object Spacing {
    /** 2 dp. */
    val xxs = 2.dp

    /** 4 dp. */
    val xs = 4.dp

    /** 8 dp. */
    val s = 8.dp

    /** 12 dp. */
    val m = 12.dp

    /** 16 dp. */
    val l = 16.dp

    /** 24 dp. */
    val xl = 24.dp

    /** 32 dp. */
    val xxl = 32.dp

    /** 48 dp. */
    val xxxl = 48.dp
}

// ── Corner radii ─────────────────────────────────────────────────────────────

/** Corner radii per component type. */
object Radius {
    /** Buttons and small tiles. */
    val button = 10.dp

    /** List rows. */
    val listRow = 12.dp

    /** Cards. */
    val card = 14.dp

    /** Sheets, floating overlays and dropdown menus. */
    val sheet = 18.dp

    /** Large modal surfaces. */
    val modal = 24.dp
}

// ── Hit targets ──────────────────────────────────────────────────────────────

/** Minimum touch target sizes. */
object HitTarget {
    /** Material 3 minimum – covers Apple HIG 44 pt. */
    val minimum = 48.dp
}

// ── Raw palette (light / dark) ───────────────────────────────────────────────

/** Raw colour palette. Hex values mirror the iOS asset catalog. */
object Palette {
    // Backgrounds – dark is a deep blue-anthracite, matching the iOS asset
    // catalog (Background.colorset dark = #0F1217). NOT the lighter #3C454E
    // that the stale iOS DesignTokens.swift code comment documents.

    /** Primary page background, light mode. */
    val backgroundLight = Color(0xFFFFFFFF)

    /** Primary page background, dark mode. */
    val backgroundDark = Color(0xFF0F1217)

    /** Secondary (grouped) background, light mode. */
    val backgroundSecondaryLight = Color(0xFFF2F2F7)

    /** Secondary (grouped) background, dark mode. */
    val backgroundSecondaryDark = Color(0xFF1B2129)

    /** Tertiary background, light mode. */
    val backgroundTertiaryLight = Color(0xFFE5E5EA)

    /** Tertiary background, dark mode. */
    val backgroundTertiaryDark = Color(0xFF2A323D)

    // Foreground / text

    /** Primary text color, light mode. */
    val onBackgroundLight = Color(0xFF11151A)

    /** Primary text color, dark mode. */
    val onBackgroundDark = Color(0xFFF2F4F7)

    // Secondary text clears WCAG AA body contrast (4.5:1) on every opaque
    // surface and on the Aurora wash wherever text is drawn on it (dark mode
    // relies on the text scrim in StudAppGradient for the header band).

    /** Secondary text color, light mode. */
    val onSurfaceVariantLight = Color(0xFF595966)

    /** Secondary text color, dark mode. */
    val onSurfaceVariantDark = Color(0xFFB0B4BE)

    // Stronger chrome hairline (~12 %): bars, search field, expand row, opaque
    // cards. Mirrors the iOS 0.12-opacity "stronger border" treatment.

    /** Chrome separator hairline, light mode. */
    val separatorLight = Color(0x2E11151A)

    /** Chrome separator hairline, dark mode. */
    val separatorDark = Color(0x2EFFFFFF)

    // Subtle hairline (~6 %) for translucent cards over the Aurora wash. Mirrors
    // the iOS WidgetCard stroke Color.primary.opacity(0.06).

    /** Translucent card outline, light mode. */
    val cardHairlineLight = Color(0x0F11151A)

    /** Translucent card outline, dark mode. */
    val cardHairlineDark = Color(0x0FFFFFFF)

    // Semantic

    /** Success status color, light mode. */
    val successLight = Color(0xFF16A34A)

    /** Success status color, dark mode. */
    val successDark = Color(0xFF22C55E)

    /** Warning status color, light mode. */
    val warningLight = Color(0xFFF59E0B)

    /** Warning status color, dark mode. */
    val warningDark = Color(0xFFFBBF24)

    /** Error / destructive color, light mode. */
    val dangerLight = Color(0xFFFF3B30)

    /** Error / destructive color, dark mode. */
    val dangerDark = Color(0xFFFF453A) // Apple system red

    /**
     * Error / destructive color for **lettering**, light mode. The signal red
     * above is made to be seen as a shape; as text it reaches only 2,8–3,6:1 on
     * the app's surfaces, which is under the minimum for body copy. This deeper
     * red carries the same meaning and clears 5,1:1 on every one of them.
     */
    val dangerOnSurfaceLight = Color(0xFFB91C1C)

    /** Error / destructive color for lettering, dark mode. */
    val dangerOnSurfaceDark = Color(0xFFFFA39A)

    /** Informational status color, light mode. */
    val infoLight = Color(0xFF0EA5E9)

    /** Informational status color, dark mode. */
    val infoDark = Color(0xFF38BDF8)
}

/**
 * Colour-scheme-resolved tokens. Provided via [LocalStudAppColors].
 *
 * @property accent Brand accent.
 * @property accentStrong High-emphasis brand accent.
 * @property accentSoft Subtle brand tint for fills.
 * @property accentOnSoft Glyph or text on an [accentSoft] tile.
 * @property background Primary page background.
 * @property backgroundSecondary Secondary (grouped) background.
 * @property backgroundTertiary Tertiary background.
 * @property onBackground Primary text color.
 * @property onSurfaceVariant Secondary text color.
 * @property separator Chrome separator hairline.
 * @property cardHairline Translucent card outline.
 * @property success Success status color.
 * @property warning Warning status color.
 * @property danger Error / destructive color for icons, dots and fills.
 * @property dangerOnSurface Error / destructive color for lettering, readable on every surface.
 * @property info Informational status color.
 * @property coursePalette The scheme's nine course tones, indexed by Stud.IP colour group.
 * @property band The scheme's band for rims and bars – never behind body text.
 * @property schemeId Id of the colour scheme these tokens come from.
 * @property isDark Whether these tokens belong to the dark appearance.
 */
data class StudAppColors(
    val accent: Color,
    val accentStrong: Color,
    val accentSoft: Color,
    val accentOnSoft: Color,
    val background: Color,
    val backgroundSecondary: Color,
    val backgroundTertiary: Color,
    val onBackground: Color,
    val onSurfaceVariant: Color,
    val separator: Color,
    val cardHairline: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerOnSurface: Color,
    val info: Color,
    val coursePalette: List<Color>,
    val band: List<Color>,
    val schemeId: String,
    val isDark: Boolean,
) {
    /** The band along the 135° axis, sampled at five evenly spaced stops. */
    val bandBrush: Brush
        get() = Brush.linearGradient(
            (0..4).map { bandColor(it / 4f) },
            start = Offset.Zero,
            end = Offset.Infinite,
        )

    /** The band's colour at [position] (0…1), interpolated between its stops. */
    fun bandColor(position: Float): Color {
        if (band.size < 2) return band.firstOrNull() ?: accent
        val scaled = position.coerceIn(0f, 1f) * (band.size - 1)
        val lower = scaled.toInt().coerceAtMost(band.size - 2)
        return lerp(band[lower], band[lower + 1], scaled - lower)
    }

    /** Deterministic colour for a course id – same id always maps to same colour. */
    fun colorForCourseId(id: String): Color {
        if (coursePalette.isEmpty()) return accent
        val hash = id.sumOf { it.code }
        return coursePalette[hash % coursePalette.size]
    }

    /**
     * Course colour: the scheme's tone for the course's Stud.IP colour group
     * ([colorGroup]) when set, else a deterministic tone from the id.
     */
    fun colorForCourse(
        colorGroup: Int?,
        id: String,
    ): Color = colorGroup?.let(coursePalette::getOrNull) ?: colorForCourseId(id)

    /** Black or white lettering on a course tone, whichever reads better (≥ 4.5:1 on every tone). */
    fun onCourseTone(tone: Color): Color {
        val dark = StudAppColorScheme.prefersDarkText(tone.toArgb() and 0xFFFFFF)
        return if (dark) Color.Black else Color.White
    }

    /** The scheme's tone for a Stud.IP course-colour group (0–8); any other value → accent. */
    fun courseGroupColor(group: Int): Color = coursePalette.getOrNull(group) ?: accent

    companion object {
        /**
         * Tokens for [scheme] in one appearance. [highContrast] (system setting
         * or low-barrier mode) picks the scheme's increased-contrast values.
         */
        fun of(
            scheme: StudAppColorScheme,
            dark: Boolean,
            highContrast: Boolean = false,
        ): StudAppColors {
            fun tone(t: StudAppColorScheme.Tone) = Color(0xFF000000 or t.value(dark, highContrast).toLong())
            fun hex(value: Int) = Color(0xFF000000 or value.toLong())
            fun pick(light: Color, darkValue: Color) = if (dark) darkValue else light
            return StudAppColors(
                accent = tone(scheme.fill),
                accentStrong = tone(scheme.strong),
                accentSoft = tone(scheme.soft),
                accentOnSoft = tone(scheme.text),
                background = pick(Palette.backgroundLight, Palette.backgroundDark),
                backgroundSecondary = pick(Palette.backgroundSecondaryLight, Palette.backgroundSecondaryDark),
                backgroundTertiary = pick(Palette.backgroundTertiaryLight, Palette.backgroundTertiaryDark),
                onBackground = pick(Palette.onBackgroundLight, Palette.onBackgroundDark),
                onSurfaceVariant = pick(Palette.onSurfaceVariantLight, Palette.onSurfaceVariantDark),
                separator = pick(Palette.separatorLight, Palette.separatorDark),
                cardHairline = pick(Palette.cardHairlineLight, Palette.cardHairlineDark),
                success = pick(Palette.successLight, Palette.successDark),
                warning = pick(Palette.warningLight, Palette.warningDark),
                danger = pick(Palette.dangerLight, Palette.dangerDark),
                dangerOnSurface = pick(Palette.dangerOnSurfaceLight, Palette.dangerOnSurfaceDark),
                info = pick(Palette.infoLight, Palette.infoDark),
                coursePalette = scheme.palette.map(::hex),
                band = scheme.band.map(::hex),
                schemeId = scheme.id,
                isDark = dark,
            )
        }

        /** Aurora tokens, light appearance. */
        fun light() = of(StudAppColorScheme.AURORA, dark = false)

        /** Aurora tokens, dark appearance. */
        fun dark() = of(StudAppColorScheme.AURORA, dark = true)
    }
}

// ── Aurora band ──────────────────────────────────────────────────────────────

/** Strengths of the scheme band where it sits behind text. */
object StudAppGradient {
    /** Opacity of the band behind the bottom tab bar; keeps inactive labels at 4.5:1. */
    const val TAB_BAR_AURORA_ALPHA = 0.22f
}

// ── Composition local accessor ───────────────────────────────────────────────

/** Returns the [StudAppColors] of the current composition. */
@Composable
@ReadOnlyComposable
fun studAppColors(): StudAppColors = LocalStudAppColors.current
