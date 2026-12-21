// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.ui.R
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Semester menu pill: brand-tinted pill with the selected semester's title and a
 * dropdown of all [semesters]; the current semester is marked in the list.
 * A menu rather than a segmented control, because the semester count grows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudAppSemesterPicker(
    semesters: List<Semester>,
    selected: Semester?,
    onSelect: (Semester) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    var expanded by remember { mutableStateOf(false) }
    val description = stringResource(R.string.ui_semester_picker_a11y, selected?.title.orEmpty())

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
    ) {
        Row(
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
                .heightIn(min = HitTarget.minimum)
                .clip(CircleShape)
                .background(colors.accentSoft)
                .border(0.5.dp, colors.accent.copy(alpha = 0.40f), CircleShape)
                .padding(horizontal = Spacing.m, vertical = Spacing.s)
                .semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.CalendarMonth,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                text = selected?.title.orEmpty(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Default.UnfoldMore,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(16.dp),
            )
        }
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val currentMarker = stringResource(R.string.ui_semester_current_marker)
            semesters.forEach { sem ->
                DropdownMenuItem(
                    text = { Text(if (sem.isCurrent) "${sem.title} $currentMarker" else sem.title) },
                    leadingIcon = if (sem.id == selected?.id) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = colors.accent) }
                    } else {
                        null
                    },
                    onClick = {
                        onSelect(sem)
                        expanded = false
                    },
                )
            }
        }
    }
}
