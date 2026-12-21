// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Segmented two-or-three-option toggle, shared across sub-bar slots
 * (Schedule day/week, Messages inbox/sent, Courses enrolled/catalogue),
 * mirroring the SwiftUI `StudAppSegmented`. Value-typed selection.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> StudAppSegmented(
    selection: T,
    options: List<T>,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selection,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                // No leading check icon – the iOS native segmented Picker shows
                // only the label on the selected pill, no checkmark.
                icon = {},
            ) {
                Text(label(option))
            }
        }
    }
}
