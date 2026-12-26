// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.R
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Generic list row – leading icon pill, title, optional subtitle, trailing
 * chevron when navigable. Mirrors iOS StudAppListRow. A row that can be
 * chosen passes [isSelected]: it shows a check circle, says its state to
 * screen readers and is tinted once chosen. Feature code maps domain types
 * into this row.
 */
@Composable
fun StudAppListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    leadingTint: Color? = null,
    isNavigable: Boolean = true,
    isSelected: Boolean? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = studAppColors()
    val rowBg = if (isSelected == true) colors.accent.copy(alpha = 0.10f) else Color.Transparent
    val openLabel = stringResource(R.string.ui_a11y_open)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .rowClickable(onClick, if (isNavigable) openLabel else null)
            .semantics { if (isSelected != null) selected = isSelected }
            .background(rowBg)
            .defaultMinSize(minHeight = HitTarget.minimum)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            // Bare accent glyph in a 28dp frame – no circular badge. Matches the
            // iOS StudAppListRow (22pt SF Symbol, accent tint, no background).
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = leadingTint ?: colors.accent,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(Spacing.m))
        }

        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.onBackground,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        if (isSelected != null) {
            Spacer(Modifier.width(Spacing.s))
            StudAppSelectionToggle(isSelected = isSelected)
        }
        if (isNavigable) {
            Spacer(Modifier.width(Spacing.s))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
    }
}

/** Adds a button-role clickable (with a screen-reader action label) when [onClick] is set. */
private fun Modifier.rowClickable(onClick: (() -> Unit)?, onClickLabel: String?): Modifier = if (onClick != null) {
    clickable(
        onClickLabel = onClickLabel,
        role = Role.Button,
        onClick = onClick,
    )
} else {
    this
}
