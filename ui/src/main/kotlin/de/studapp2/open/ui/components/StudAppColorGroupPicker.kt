// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * The nine course tones of the active scheme as swatches. The chosen one
 * carries a check mark and a ring – never colour alone – and every swatch is
 * named by [label] for TalkBack.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StudAppColorGroupPicker(
    selected: Int?,
    label: (Int) -> String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        colors.coursePalette.forEachIndexed { group, tone ->
            val isSelected = group == selected
            Box(
                Modifier
                    .size(HitTarget.minimum)
                    .clip(CircleShape)
                    .then(if (isSelected) Modifier.border(2.dp, colors.onBackground, CircleShape) else Modifier)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(group) }
                    .semantics { contentDescription = label(group) }
                    .testTag("course.color.option.$group"),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.padding(5.dp).size(38.dp).clip(CircleShape).background(tone), Alignment.Center) {
                    if (isSelected) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = colors.onCourseTone(tone))
                    }
                }
            }
        }
    }
}
