// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import de.studapp2.open.ui.theme.studAppColors

/**
 * Unified header row for action-menu-driven sheets (pin editor, file preview,
 * …) so every such sheet reads as a sibling instead of a hand-rolled row. The
 * visual twin of the iOS `StudAppFormSheet` navigation-bar chrome: an optional
 * [leading] cancel/close action, the bold [title], and an optional [trailing]
 * primary action. Host it at the top of a `ModalBottomSheet` column.
 */
@Composable
fun StudAppFormSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    leading: FormSheetAction? = null,
    trailing: FormSheetAction? = null,
) {
    val colors = studAppColors()
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        leading?.let { action ->
            TextButton(onClick = action.onClick, enabled = action.enabled) {
                Text(action.label, modifier = Modifier.alpha(if (action.enabled) 1f else 0.5f))
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        trailing?.let { action ->
            TextButton(onClick = action.onClick, enabled = action.enabled) {
                Text(action.label, modifier = Modifier.alpha(if (action.enabled) 1f else 0.5f))
            }
        }
    }
}

/**
 * A leading- or trailing-edge action for [StudAppFormSheetHeader]: a text
 * button that mirrors the iOS form-sheet toolbar buttons (cancel on the
 * leading edge, a primary confirm on the trailing edge). Disabled state dims
 * to 0.5 in addition to the semantic disabled trait – status is never signalled
 * by colour alone.
 *
 * @property label Button text.
 * @property enabled Whether the action can be triggered.
 * @property onClick Invoked when the button is tapped.
 */
data class FormSheetAction(
    val label: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)
