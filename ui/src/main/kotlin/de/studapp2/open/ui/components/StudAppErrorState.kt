// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.studapp2.open.ui.theme.studAppColors

/**
 * Brand error state – reuses StudAppEmptyState but with a warning glyph and
 * danger colouring so an error is never mistaken for a generic empty state
 * (status never by absence/colour alone). Mirrors iOS StudAppErrorState
 * (exclamationmark.triangle.fill + danger tint).
 */
@Composable
fun StudAppErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val colors = studAppColors()
    StudAppEmptyState(
        icon = Icons.Default.ErrorOutline,
        title = title,
        description = message,
        actionLabel = retryLabel,
        onAction = onRetry,
        modifier = modifier,
        iconTint = colors.danger,
        iconBackground = colors.danger.copy(alpha = 0.12f),
        secondaryLabel = secondaryLabel,
        onSecondary = onSecondary,
    )
}
