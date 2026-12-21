// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.sp

/**
 * Forces [LatoFamily] onto every style of a [Typography] without touching its
 * sizes, weights or line-heights, so no Material text style can silently fall
 * back to the platform Roboto default.
 */
private fun Typography.withLato(): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = LatoFamily),
    displayMedium = displayMedium.copy(fontFamily = LatoFamily),
    displaySmall = displaySmall.copy(fontFamily = LatoFamily),
    headlineLarge = headlineLarge.copy(fontFamily = LatoFamily),
    headlineMedium = headlineMedium.copy(fontFamily = LatoFamily),
    headlineSmall = headlineSmall.copy(fontFamily = LatoFamily),
    titleLarge = titleLarge.copy(fontFamily = LatoFamily),
    titleMedium = titleMedium.copy(fontFamily = LatoFamily),
    titleSmall = titleSmall.copy(fontFamily = LatoFamily),
    bodyLarge = bodyLarge.copy(fontFamily = LatoFamily),
    bodyMedium = bodyMedium.copy(fontFamily = LatoFamily),
    bodySmall = bodySmall.copy(fontFamily = LatoFamily),
    labelLarge = labelLarge.copy(fontFamily = LatoFamily),
    labelMedium = labelMedium.copy(fontFamily = LatoFamily),
    labelSmall = labelSmall.copy(fontFamily = LatoFamily),
)

/**
 * StudApp typography – Lato as the brand family.
 * Lato Bold for headings + emphasis, Lato Regular for body copy.
 * Sizes mirror the iOS StudAppFont presets (largeTitle 34 … caption 12).
 *
 * Built from the Material default first via [withLato], so the few styles that
 * are not explicitly tuned below (displayMedium / displaySmall) still render in
 * Lato rather than the platform default.
 */
val StudAppTypography = Typography().withLato().copy(
    displayLarge = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 41.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = LatoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

/** Breaks long words at syllables with a hyphen instead of anywhere (German course titles). */
fun TextStyle.hyphenated(): TextStyle = copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)
