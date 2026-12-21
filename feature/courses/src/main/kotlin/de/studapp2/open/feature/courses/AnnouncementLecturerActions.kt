// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.AnnouncementEditError
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.theme.studAppColors

/**
 * Header menu with "Bearbeiten" and "Löschen" for an announcement of a course
 * the user teaches; nothing for everyone else. Owns the delete confirmation,
 * the progress while deleting and the failure dialog, and calls [onDeleted]
 * once the announcement is gone so the caller can leave its detail.
 *
 * Shown by role, as the other lecturer actions are; Stud.IP stays the
 * authority and a refusal is reported, not hidden.
 */
@Composable
fun AnnouncementLecturerMenu(
    viewModel: CoursesViewModel,
    announcement: Announcement,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val teaching by viewModel.teachingCourseIds.collectAsStateWithLifecycle()
    val editState by viewModel.announcementEditState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable(announcement.id) { mutableStateOf(false) }
    DeletedConfirmation(viewModel, announcement.id, onDeleted)
    if (!viewModel.canEditAnnouncement(announcement, teaching)) return

    if ((editState as? CoursesViewModel.AnnouncementEditState.Deleting)?.id == announcement.id) {
        val deleting = stringResource(R.string.announcement_deleting)
        CircularProgressIndicator(
            color = studAppColors().accent,
            strokeWidth = 2.dp,
            modifier = modifier.size(24.dp).semantics { contentDescription = deleting },
        )
    } else {
        StudAppHeaderActionMenu(
            contentDescription = stringResource(R.string.announcement_actions_menu),
            modifier = modifier.testTag("announcement.detail.menu"),
        ) { dismiss ->
            StudAppMenuItem(
                icon = Icons.Default.Edit,
                text = stringResource(R.string.announcement_action_edit),
                onClick = {
                    dismiss()
                    onEdit()
                },
            )
            StudAppMenuItem(
                icon = Icons.Default.Delete,
                text = stringResource(R.string.announcement_action_delete),
                onClick = {
                    dismiss()
                    confirmDelete = true
                },
            )
        }
    }
    if (confirmDelete) {
        DeleteAnnouncementDialog(
            onConfirm = {
                confirmDelete = false
                viewModel.deleteAnnouncement(announcement.id)
            },
            onDismiss = { confirmDelete = false },
        )
    }
    (editState as? CoursesViewModel.AnnouncementEditState.DeleteFailed)
        ?.takeIf { it.id == announcement.id }
        ?.let { failed ->
            DeleteFailedDialog(
                reason = failed.reason,
                onRetry = { viewModel.deleteAnnouncement(announcement.id) },
                onDismiss = viewModel::resetAnnouncementEdit,
            )
        }
}

/** Toast and [onDeleted] once [announcementId] is deleted or found already gone. */
@Composable
private fun DeletedConfirmation(viewModel: CoursesViewModel, announcementId: String, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val deleted by rememberUpdatedState(onDeleted)
    LaunchedEffect(viewModel, announcementId) {
        viewModel.announcementEditDone.collect { done ->
            if (done.id != announcementId) return@collect
            val message = when (done.outcome) {
                CoursesViewModel.AnnouncementEditOutcome.Deleted -> R.string.announcement_deleted
                CoursesViewModel.AnnouncementEditOutcome.AlreadyRemoved -> R.string.announcement_already_removed
                CoursesViewModel.AnnouncementEditOutcome.Saved -> return@collect
            }
            Toast.makeText(context, resources.getString(message), Toast.LENGTH_SHORT).show()
            deleted()
        }
    }
}

@Composable
private fun DeleteAnnouncementDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.announcement_delete_title)) },
        text = { Text(stringResource(R.string.announcement_delete_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.announcement_delete_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.course_cancel)) } },
    )
}

/** Why deleting failed; a passing network problem offers to try again. */
@Composable
private fun DeleteFailedDialog(reason: AnnouncementEditError, onRetry: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.announcement_delete_failed_title)) },
        text = { Text(stringResource(announcementEditErrorLabel(reason))) },
        confirmButton = {
            if (reason == AnnouncementEditError.Network) {
                TextButton(onClick = onRetry) { Text(stringResource(R.string.announcement_retry)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.announcement_dismiss)) }
            }
        },
        dismissButton = if (reason == AnnouncementEditError.Network) {
            { TextButton(onClick = onDismiss) { Text(stringResource(R.string.announcement_dismiss)) } }
        } else {
            null
        },
    )
}
