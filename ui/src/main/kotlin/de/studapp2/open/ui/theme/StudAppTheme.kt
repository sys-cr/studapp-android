// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Provides the colour-scheme-resolved [StudAppColors] to the composition tree. */
val LocalStudAppColors = staticCompositionLocalOf { StudAppColors.light() }

/** True when the user enabled the app-internal low-barrier accessibility mode.
 *  Consumed via [rememberHighContrast] to drop the translucent Aurora wash in
 *  favour of opaque, higher-contrast surfaces. */
val LocalLowBarrier = staticCompositionLocalOf { false }

// Material draws primary as text (text buttons, links) as well as fills, so it
// takes the accent's text role; filled controls of our own use [StudAppColors.accent].
private fun materialLight(c: StudAppColors) = lightColorScheme(
    primary = c.accentOnSoft,
    onPrimary = Color.White,
    primaryContainer = c.accentSoft,
    onPrimaryContainer = c.accentStrong,
    secondary = c.info,
    background = c.background,
    onBackground = c.onBackground,
    surface = c.background,
    onSurface = c.onBackground,
    surfaceVariant = c.backgroundSecondary,
    onSurfaceVariant = c.onSurfaceVariant,
    outline = c.separator,
    error = c.danger,
)

private fun materialDark(c: StudAppColors) = darkColorScheme(
    primary = c.accentOnSoft,
    // The text role is light in dark mode; the page colour reads on it by construction.
    onPrimary = c.background,
    primaryContainer = c.accentSoft,
    onPrimaryContainer = c.accentStrong,
    secondary = c.info,
    background = c.background,
    onBackground = c.onBackground,
    surface = c.background,
    onSurface = c.onBackground,
    surfaceVariant = c.backgroundSecondary,
    onSurfaceVariant = c.onSurfaceVariant,
    outline = c.separator,
    error = c.danger,
)

/**
 * Top-level StudApp Compose theme – applies the chosen colour [scheme] and Lato
 * typography. With the system's high-contrast text or the low-barrier mode the
 * scheme's increased-contrast values apply. Dynamic Color is intentionally
 * disabled so the scheme is never overridden by Material You.
 */
@Composable
fun StudAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    lowBarrier: Boolean = false,
    scheme: StudAppColorScheme = StudAppColorScheme.AURORA,
    content: @Composable () -> Unit,
) {
    val highContrast = rememberSystemHighContrast() || lowBarrier
    val studColors = StudAppColors.of(scheme, dark = darkTheme, highContrast = highContrast)
    val materialColors = if (darkTheme) materialDark(studColors) else materialLight(studColors)

    CompositionLocalProvider(
        LocalStudAppColors provides studColors,
        LocalLowBarrier provides lowBarrier,
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = StudAppTypography,
            content = content,
        )
    }
}
