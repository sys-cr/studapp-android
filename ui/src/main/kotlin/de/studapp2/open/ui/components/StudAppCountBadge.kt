// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.studAppColors

/**
 * Count badge for a card header (e.g. the unread overflow count on the home
 * widgets), mirroring the iOS `WidgetCardCountBadge`: a 22 dp minimum circle,
 * brand-filled with white text in light mode and inverted to white@0.9 with a
 * black number in dark mode, so it stays legible on the near-black dark page
 * background. Decorative – the count is already conveyed by the row content, so
 * it is hidden from accessibility.
 */
@Composable
fun StudAppCountBadge(text: String, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    val fill = if (colors.isDark) Color.White.copy(alpha = 0.9f) else colors.accent
    val label = if (colors.isDark) Color.Black else Color.White
    Box(
        modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .background(fill, CircleShape)
            .padding(horizontal = 7.dp)
            // Decorative: the count is already conveyed by the card content.
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = label,
        )
    }
}
