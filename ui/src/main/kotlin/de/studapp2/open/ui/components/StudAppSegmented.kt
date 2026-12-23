// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Segmented two-or-three-option toggle, shared across sub-bar slots
 * (Schedule day/week, Messages inbox/sent, Courses enrolled/catalogue),
 * mirroring the SwiftUI `StudAppSegmented`. Value-typed selection.
 *
 * [badge] returns a screen-reader text for an option that should carry a
 * small accent status dot after its label (e.g. "there are unread messages"),
 * or null for none, the default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> StudAppSegmented(
    selection: T,
    options: List<T>,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    badge: (T) -> String? = { null },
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
                SegmentLabel(label(option), badge(option))
            }
        }
    }
}

/** Segment text, followed by an 8 dp accent dot when [badge] is set. */
@Composable
private fun SegmentLabel(text: String, badge: String?) {
    if (badge == null) {
        Text(text)
        return
    }
    val accent = studAppColors().accent
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.s - 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The dot keeps its size; a long label gives way and ends in an ellipsis.
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Box(Modifier.size(8.dp).background(accent, CircleShape).semantics { contentDescription = badge })
    }
}
