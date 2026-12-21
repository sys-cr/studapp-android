// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * The "N new messages" marker between what was read and what was not.
 *
 * @param text Already localised and pluralised wording.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberUnreadDivider(text: String, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        BlubberDividerLine(Modifier.weight(1f))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentOnSoft,
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.accentSoft)
                .padding(horizontal = Spacing.s, vertical = Spacing.xxs)
                .semantics { heading() },
        )
        BlubberDividerLine(Modifier.weight(1f))
    }
}

@Composable
private fun BlubberDividerLine(modifier: Modifier) {
    val colors = studAppColors()
    Box(
        modifier
            .height(1.dp)
            .background(colors.accent.copy(alpha = LINE_ALPHA)),
    )
}

/**
 * A hole in the known history: names the period and loads it when tapped.
 *
 * @param title Localised caption, e.g. "load older messages".
 * @param onClick Loads the missing period.
 * @param modifier Layout modifier.
 * @param periodText Localised date range of the hole; empty at the very top.
 * @param isLoading Whether the load is already running.
 */
@Composable
fun BlubberGapRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    periodText: String = "",
    isLoading: Boolean = false,
) {
    val colors = studAppColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clip(RoundedCornerShape(Radius.button))
            .background(colors.backgroundSecondary)
            .clickable(enabled = !isLoading, onClickLabel = title, role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .defaultMinSize(minHeight = HitTarget.minimum),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                imageVector = Icons.Filled.ArrowUpward,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(Spacing.s))
        Column {
            Text(text = title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            if (periodText.isNotEmpty()) {
                Text(
                    text = periodText,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

private const val LINE_ALPHA = 0.4f
