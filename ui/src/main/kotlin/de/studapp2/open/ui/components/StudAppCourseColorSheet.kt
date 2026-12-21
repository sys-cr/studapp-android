// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.studapp2.open.ui.R
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** Stud.IP colour groups a course can carry. */
private const val COLOR_GROUPS = 9

/**
 * Lets the user give a course one of the scheme's nine tones. The choice stays
 * in the app – the tone follows the colour scheme, so Stud.IP is not told.
 *
 * Lives here rather than in a feature module because the colour reaches the
 * course list, the course page and the timetable, and feature modules do not
 * see each other.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun StudAppCourseColorSheet(
    courseTitle: String,
    selected: Int?,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.l).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            StudAppFormSheetHeader(
                title = stringResource(R.string.ui_course_color_title),
                trailing = FormSheetAction(
                    label = stringResource(R.string.ui_course_color_close),
                    onClick = onDismiss,
                ),
            )
            Text(courseTitle, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
            val labels = (0 until COLOR_GROUPS).map { stringResource(R.string.ui_course_color_option, it + 1) }
            StudAppColorGroupPicker(
                selected = selected,
                label = { group -> labels.getOrElse(group) { "" } },
                onSelect = onSelect,
            )
            Text(
                stringResource(R.string.ui_course_color_footnote),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
