// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.studAppColors

/**
 * Header action-menu row: a brand-tinted leading glyph + label, mirroring the
 * iOS context-menu items (every item carries an icon). Use inside the
 * [StudAppHeaderActionMenu] `menuContent` slot in place of a bare
 * `DropdownMenuItem`.
 */
@Composable
fun StudAppMenuItem(
    icon: ImageVector,
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val colors = studAppColors()
    DropdownMenuItem(
        text = { Text(text) },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
        },
        enabled = enabled,
        onClick = onClick,
    )
}
