// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.studAppColors

/** Test tag of the [StudAppHeaderActionMenu] button. */
const val HEADER_ACTION_MENU_TAG = "navbar.action_menu"

/**
 * Trailing-slot action-menu bubble of the unified nav bar , mirroring
 * the SwiftUI `StudAppHeaderActionMenu`. A 34 dp circle (brand fill in light mode,
 * white in dark) with the Stud.IP `action` three-dots glyph, opening a dropdown
 * whose items the caller supplies. Hit target 48 dp (Material 3 minimum).
 */
@Composable
fun StudAppHeaderActionMenu(
    contentDescription: String,
    modifier: Modifier = Modifier,
    menuContent: @Composable (dismiss: () -> Unit) -> Unit,
) {
    val colors = studAppColors()
    var expanded by remember { mutableStateOf(false) }
    val bubbleFill = if (colors.isDark) Color.White.copy(alpha = 0.9f) else colors.accent
    val glyphColor = if (colors.isDark) Color.Black else Color.White

    Box(modifier = modifier) {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(48.dp).testTag(HEADER_ACTION_MENU_TAG),
        ) {
            Box(
                Modifier.size(34.dp).background(bubbleFill, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                StudAppIcon(
                    symbol = StudAppSymbol.Action,
                    contentDescription = contentDescription,
                    size = 17.dp,
                    tint = glyphColor,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(Radius.sheet),
        ) {
            menuContent { expanded = false }
        }
    }
}
