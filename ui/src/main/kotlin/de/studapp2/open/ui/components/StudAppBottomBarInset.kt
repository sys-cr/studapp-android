// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Height the floating tab bar covers at the bottom of the screen, gesture area
 * included. Content scrolls underneath the bar, so scrolling containers add it
 * below their last item and bottom-anchored elements (buttons, snackbars,
 * input rows) sit above it. 0 dp outside the main shell and while the keyboard
 * is open.
 */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/** The current [LocalBottomBarInset]. */
@Composable
@ReadOnlyComposable
fun bottomBarInset(): Dp = LocalBottomBarInset.current

/** Padding that keeps the last item of a list clear of the floating tab bar. */
@Composable
@ReadOnlyComposable
fun bottomBarPadding(): PaddingValues = PaddingValues(bottom = LocalBottomBarInset.current)

/** [base] with the floating tab bar's height added at the bottom. */
@Composable
@ReadOnlyComposable
fun bottomBarPadding(base: PaddingValues): PaddingValues {
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = base.calculateStartPadding(direction),
        top = base.calculateTopPadding(),
        end = base.calculateEndPadding(direction),
        bottom = base.calculateBottomPadding() + LocalBottomBarInset.current,
    )
}
