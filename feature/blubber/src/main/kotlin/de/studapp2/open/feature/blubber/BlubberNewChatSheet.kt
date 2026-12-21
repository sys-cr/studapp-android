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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.ui.components.StudAppPrimaryButton
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.blubber.BlubberPersonAvatar
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
/**
 * Starts a private chat: pick the people, write the first message. The chat
 * only comes into being with that message, which is why the sheet says so.
 *
 * @param onCreated Called with the new chat once it exists.
 * @param onDismiss Closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BlubberNewChatSheet(
    onCreated: (BlubberThread) -> Unit,
    onDismiss: () -> Unit,
) {
    val viewModel = LocalBlubberViewModels.current.newChat()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var searchText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(state.created) { state.created?.let(onCreated) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
            Text(
                text = stringResource(R.string.blubber_new_chat_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.blubber_new_chat_people),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = Spacing.s),
            )
            state.chosen.forEach { person ->
                BlubberChosenPersonRow(person = person, onRemove = { viewModel.remove(person) })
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
            state.candidates.forEach { person ->
                BlubberCandidateRow(person = person, onChoose = {
                    searchText = ""
                    viewModel.choose(person)
                })
            }
            OutlinedTextField(
                value = state.message,
                onValueChange = viewModel::onMessageChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.s),
                label = { Text(stringResource(R.string.blubber_new_chat_message)) },
                shape = RoundedCornerShape(Radius.card),
                maxLines = MAX_MESSAGE_LINES,
            )
            Text(
                text = stringResource(
                    if (state.resumable) R.string.blubber_new_chat_retry_hint else R.string.blubber_new_chat_footer,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = studAppColors().onSurfaceVariant,
                modifier = Modifier.padding(vertical = Spacing.s),
            )
            StudAppPrimaryButton(
                text = stringResource(
                    if (state.resumable) R.string.blubber_retry else R.string.blubber_new_chat_send,
                ),
                onClick = viewModel::start,
                enabled = viewModel.canStart(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.l),
            )
        }
    }
}

@Composable
private fun BlubberChosenPersonRow(person: UserProfile, onRemove: () -> Unit) {
    BlubberPersonPickerRow(
        person = person,
        actionLabel = stringResource(R.string.blubber_bubble_discard),
        onClick = onRemove,
    )
}

@Composable
private fun BlubberCandidateRow(person: UserProfile, onChoose: () -> Unit) {
    BlubberPersonPickerRow(
        person = person,
        actionLabel = stringResource(R.string.blubber_participants_invite),
        onClick = onChoose,
    )
}

@Composable
private fun BlubberPersonPickerRow(person: UserProfile, actionLabel: String, onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = HitTarget.minimum)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BlubberPersonAvatar(name = person.fullName)
        Spacer(Modifier.width(Spacing.s))
        Text(text = person.fullName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(text = actionLabel, style = MaterialTheme.typography.labelMedium, color = colors.accentOnSoft)
    }
}

private const val MAX_MESSAGE_LINES = 4
