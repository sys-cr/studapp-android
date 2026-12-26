// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.ui.components.FormSheetAction
import de.studapp2.open.ui.components.StudAppFormSheetHeader
import de.studapp2.open.ui.components.StudAppListRow
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Who takes part in a private chat, with the way to invite more people and to
 * leave. Removing someone else is not offered because Stud.IP does not allow
 * it – the sheet says so instead of showing a control that always fails.
 *
 * @param threadId The private chat.
 * @param onLeft Called once the user has left.
 * @param onDismiss Closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BlubberParticipantsSheet(
    threadId: String,
    onLeft: () -> Unit,
    onDismiss: () -> Unit,
) {
    val viewModel = LocalBlubberViewModels.current.participants(threadId)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val candidates by viewModel.candidates.collectAsStateWithLifecycle()
    var searchText by rememberSaveable { mutableStateOf("") }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(threadId) { viewModel.load() }
    LaunchedEffect(state.left) { if (state.left) onLeft() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            StudAppFormSheetHeader(
                title = stringResource(R.string.blubber_participants_title),
                leading = FormSheetAction(stringResource(R.string.blubber_channel_editing_cancel), onClick = onDismiss),
                modifier = Modifier.padding(horizontal = Spacing.s),
            )
            BlubberFormSection(header = stringResource(R.string.blubber_participants_header)) {
                if (state.loadFailed && state.people.isEmpty()) {
                    StudAppListRow(
                        title = stringResource(R.string.blubber_participants_load_failed),
                        subtitle = stringResource(R.string.blubber_retry),
                        isNavigable = false,
                        onClick = viewModel::load,
                    )
                }
                state.people.forEachIndexed { index, person ->
                    if (index > 0) BlubberFormDivider()
                    StudAppListRow(
                        title = person.fullName,
                        subtitle = if (person.id == state.currentUserId) {
                            stringResource(R.string.blubber_participants_you)
                        } else {
                            null
                        },
                        isNavigable = false,
                    )
                }
            }
            BlubberInviteSection(
                searchText = searchText,
                candidates = candidates,
                onSearchChange = {
                    searchText = it
                    viewModel.search(it)
                },
                onInvite = { person ->
                    searchText = ""
                    viewModel.invite(person)
                },
            )
            BlubberFormSection(header = null, footer = stringResource(R.string.blubber_participants_leave_footer)) {
                BlubberLeaveRow(enabled = state.currentUserId.isNotEmpty(), onClick = { confirmLeave = true })
            }
        }
    }

    if (confirmLeave) BlubberLeaveDialog(onConfirm = viewModel::leave, onDismiss = { confirmLeave = false })
    if (state.failed) {
        AlertDialog(
            onDismissRequest = viewModel::acknowledgeFailure,
            title = { Text(stringResource(R.string.blubber_participants_failed)) },
            confirmButton = {
                TextButton(onClick = viewModel::acknowledgeFailure) { Text(stringResource(R.string.blubber_ok)) }
            },
        )
    }
}

/** The search for people to invite; a hit is invited with a tap. */
@Composable
private fun BlubberInviteSection(
    searchText: String,
    candidates: List<UserProfile>,
    onSearchChange: (String) -> Unit,
    onInvite: (UserProfile) -> Unit,
) {
    BlubberFormSection(header = stringResource(R.string.blubber_participants_invite)) {
        StudAppSearchField(
            text = searchText,
            onTextChange = onSearchChange,
            placeholder = stringResource(R.string.blubber_new_chat_search),
            clearContentDescription = stringResource(R.string.blubber_search_clear),
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
        )
        candidates.forEach { person ->
            BlubberFormDivider()
            StudAppListRow(
                title = person.fullName,
                leadingIcon = Icons.Outlined.PersonAddAlt,
                isNavigable = false,
                onClick = { onInvite(person) },
            )
        }
    }
}

@Composable
private fun BlubberLeaveRow(enabled: Boolean, onClick: () -> Unit) {
    val danger = with(studAppColors()) { if (enabled) dangerOnSurface else onSurfaceVariant }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = HitTarget.minimum)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.Logout,
            contentDescription = null,
            tint = danger,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(Spacing.m))
        Text(
            text = stringResource(R.string.blubber_participants_leave),
            style = MaterialTheme.typography.bodyLarge,
            color = danger,
        )
    }
}

@Composable
private fun BlubberLeaveDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.blubber_participants_leave_title)) },
        text = { Text(stringResource(R.string.blubber_participants_leave_message)) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) {
                Text(
                    text = stringResource(R.string.blubber_participants_leave_confirm),
                    color = studAppColors().dangerOnSurface,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.blubber_channel_editing_cancel)) }
        },
    )
}
