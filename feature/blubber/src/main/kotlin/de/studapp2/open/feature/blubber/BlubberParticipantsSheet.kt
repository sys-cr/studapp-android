// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.blubber.BlubberPersonAvatar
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
    var confirmLeave by remember { mutableStateOf(false) }

    LaunchedEffect(threadId) { viewModel.load() }
    LaunchedEffect(state.left) { if (state.left) onLeft() }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
            Text(
                text = stringResource(R.string.blubber_participants_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            state.people.forEach { person ->
                BlubberPersonRow(
                    person = person,
                    trailing = if (person.id == state.currentUserId) {
                        stringResource(R.string.blubber_participants_you)
                    } else {
                        null
                    },
                    onClick = null,
                )
            }
            if (state.failed) {
                Text(
                    text = stringResource(R.string.blubber_participants_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = studAppColors().dangerOnSurface,
                )
            }
            StudAppSearchField(
                text = searchText,
                onTextChange = {
                    searchText = it
                    viewModel.search(it)
                },
                placeholder = stringResource(R.string.blubber_new_chat_search),
                clearContentDescription = stringResource(R.string.blubber_search_clear),
                modifier = Modifier.padding(vertical = Spacing.s),
            )
            candidates.forEach { person ->
                BlubberPersonRow(
                    person = person,
                    trailing = stringResource(R.string.blubber_participants_invite),
                    onClick = {
                        searchText = ""
                        viewModel.invite(person)
                    },
                )
            }
            Text(
                text = stringResource(R.string.blubber_participants_leave_footer),
                style = MaterialTheme.typography.labelSmall,
                color = studAppColors().onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.s),
            )
            TextButton(onClick = { confirmLeave = true }) {
                Text(
                    text = stringResource(R.string.blubber_participants_leave),
                    color = studAppColors().dangerOnSurface,
                )
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.blubber_participants_leave_title)) },
            text = { Text(stringResource(R.string.blubber_participants_leave_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    viewModel.leave()
                }) {
                    Text(stringResource(R.string.blubber_participants_leave_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) {
                    Text(stringResource(R.string.blubber_channel_editing_cancel))
                }
            },
        )
    }
}

@Composable
private fun BlubberPersonRow(person: UserProfile, trailing: String?, onClick: (() -> Unit)?) {
    val colors = studAppColors()
    val openLabel = stringResource(R.string.blubber_participants_invite)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
                },
            )
            .defaultMinSize(minHeight = HitTarget.minimum)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BlubberPersonAvatar(name = person.fullName)
        Spacer(Modifier.width(Spacing.s))
        Text(
            text = person.fullName,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(text = trailing, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}
