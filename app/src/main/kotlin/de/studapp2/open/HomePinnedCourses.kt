// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Course
import de.studapp2.open.feature.courses.CourseQuickAction
import de.studapp2.open.ui.components.FormSheetAction
import de.studapp2.open.ui.components.SectionHeadingGap
import de.studapp2.open.ui.components.StudAppCourseTile
import de.studapp2.open.ui.components.StudAppFormSheetHeader
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppSectionHeading
import de.studapp2.open.ui.components.StudAppTileGrid
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/**
 * Pinned courses as tiles in their course tone. A tap opens the course; a long
 * press (and TalkBack's actions) offers the upload and, for lecturers, mass
 * mail, announcement and the participant list – each opens the course with
 * that action started (the course detail is the role authority).
 */
@Composable
internal fun PinnedCoursesSection(
    pinned: List<Course>,
    teaching: Set<String>,
    onOpenCourse: (String) -> Unit,
    onCourseAction: (courseId: String, action: CourseQuickAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SectionHeadingGap)) {
        StudAppSectionHeading(stringResource(R.string.home_pinned))
        StudAppTileGrid(pinned) { course, tileModifier ->
            PinnedCourseTile(
                course = course,
                actions = quickActions(course.id in teaching),
                onOpen = { onOpenCourse(course.id) },
                onAction = { onCourseAction(course.id, it) },
                modifier = tileModifier,
            )
        }
    }
}

private fun quickActions(isLecturer: Boolean): List<CourseQuickAction> = if (isLecturer) {
    listOf(
        CourseQuickAction.Upload,
        CourseQuickAction.MassMail,
        CourseQuickAction.Announce,
        CourseQuickAction.Participants,
    )
} else {
    listOf(CourseQuickAction.Upload)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinnedCourseTile(
    course: Course,
    actions: List<CourseQuickAction>,
    onOpen: () -> Unit,
    onAction: (CourseQuickAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    var menuOpen by remember { mutableStateOf(false) }
    val labels = actions.associateWith { quickActionLabel(it) }
    Box(modifier) {
        StudAppCourseTile(
            title = course.displayTitle,
            tone = colors.colorForCourse(course.colorGroup, course.id),
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClickLabel = stringResource(UiR.string.ui_a11y_open_course),
                    role = Role.Button,
                    onLongClick = { menuOpen = true },
                    onClick = onOpen,
                )
                .semantics {
                    customActions = actions.map { action ->
                        CustomAccessibilityAction(labels.getValue(action)) {
                            onAction(action)
                            true
                        }
                    }
                }
                .testTag("pinned_courses.card.open.${course.id}"),
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            actions.forEach { action ->
                StudAppMenuItem(
                    icon = quickActionIcon(action),
                    text = labels.getValue(action),
                    onClick = {
                        menuOpen = false
                        onAction(action)
                    },
                )
            }
        }
    }
}

@Composable
private fun quickActionLabel(action: CourseQuickAction): String = stringResource(
    when (action) {
        CourseQuickAction.MassMail -> R.string.home_qa_massmail
        CourseQuickAction.Announce -> R.string.home_qa_announce
        CourseQuickAction.Participants -> R.string.home_qa_participants
        CourseQuickAction.Upload -> R.string.home_qa_upload
    },
)

private fun quickActionIcon(action: CourseQuickAction): ImageVector = when (action) {
    CourseQuickAction.MassMail -> Icons.AutoMirrored.Filled.Send
    CourseQuickAction.Announce -> Icons.Default.Campaign
    CourseQuickAction.Participants -> Icons.Default.People
    CourseQuickAction.Upload -> Icons.Default.Upload
}

/**
 * Pinned-courses editor sheet – mirrors the iOS LecturerQuickActionsEditorSheet.
 * Lists the courses of the current semester and, in their own section, every
 * study group, each with a pin switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PinCourseEditorSheet(
    viewModel: HomeViewModel,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    val candidates by viewModel.pinCandidates.collectAsStateWithLifecycle()
    val pinnedIds by viewModel.pinnedIds.collectAsStateWithLifecycle()
    val onToggle: (Course, Boolean) -> Unit = { course, pin ->
        if (pin) viewModel.pin(course.id) else viewModel.unpin(course.id)
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.l).padding(bottom = Spacing.xl)) {
            StudAppFormSheetHeader(
                title = stringResource(R.string.home_pin_editor_title),
                trailing = FormSheetAction(
                    label = stringResource(R.string.home_pin_editor_done),
                    onClick = onDismiss,
                ),
            )
            if (candidates.courses.isEmpty() && candidates.studyGroups.isEmpty()) {
                PinEditorSectionLabel(stringResource(R.string.home_pin_editor_section))
                Text(
                    text = stringResource(R.string.home_pin_editor_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = Spacing.m),
                )
            } else {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (candidates.courses.isNotEmpty()) {
                        PinEditorSectionLabel(stringResource(R.string.home_pin_editor_section))
                        candidates.courses.forEach { course ->
                            PinEditorRow(course, isPinned = course.id in pinnedIds, onToggle = onToggle)
                        }
                    }
                    if (candidates.studyGroups.isNotEmpty()) {
                        PinEditorSectionLabel(stringResource(R.string.home_pin_editor_study_groups))
                        candidates.studyGroups.forEach { course ->
                            PinEditorRow(course, isPinned = course.id in pinnedIds, onToggle = onToggle)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinEditorSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = studAppColors().onSurfaceVariant,
        modifier = Modifier.padding(vertical = Spacing.xs),
    )
}

@Composable
private fun PinEditorRow(course: Course, isPinned: Boolean, onToggle: (Course, Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = course.displayTitle,
            style = MaterialTheme.typography.bodyLarge,
            color = studAppColors().onBackground,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = isPinned,
            onCheckedChange = { onToggle(course, it) },
        )
    }
}
