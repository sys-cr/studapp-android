// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.ui.components.FormSheetAction
import de.studapp2.open.ui.components.StudAppFormSheetHeader
import de.studapp2.open.ui.components.StudAppListRow
import de.studapp2.open.ui.components.StudAppSearchField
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

    DisposableEffect(viewModel) {
        viewModel.onOpened()
        onDispose { viewModel.onClosed() }
    }
    LaunchedEffect(state.created) {
        state.created?.let { thread ->
            viewModel.consumeCreated()
            onCreated(thread)
        }
    }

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
                title = stringResource(R.string.blubber_new_chat_title),
                leading = FormSheetAction(stringResource(R.string.blubber_channel_editing_cancel), onClick = onDismiss),
                trailing = FormSheetAction(
                    label = stringResource(
                        if (state.resumable) R.string.blubber_retry else R.string.blubber_new_chat_send,
                    ),
                    enabled = viewModel.canStart(),
                    onClick = viewModel::start,
                ),
                modifier = Modifier.padding(horizontal = Spacing.s),
            )
            BlubberPeopleSection(
                state = state,
                searchText = searchText,
                onSearchChange = {
                    searchText = it
                    viewModel.search(it)
                },
                onToggle = viewModel::toggle,
                onRemove = viewModel::remove,
            )
            BlubberFormSection(
                header = stringResource(R.string.blubber_new_chat_message_header),
                footer = stringResource(
                    if (state.resumable) R.string.blubber_new_chat_retry_hint else R.string.blubber_new_chat_footer,
                ),
                footerColor = if (state.resumable) studAppColors().dangerOnSurface else Color.Unspecified,
            ) {
                BlubberFormTextField(
                    value = state.message,
                    onValueChange = viewModel::onMessageChange,
                    placeholder = stringResource(R.string.blubber_new_chat_message),
                    minLines = MIN_MESSAGE_LINES,
                    maxLines = MAX_MESSAGE_LINES,
                    readOnly = state.messageLocked,
                )
            }
            if (state.resumable) {
                TextButton(
                    onClick = {
                        searchText = ""
                        viewModel.search("")
                        viewModel.requestDiscard()
                    },
                    enabled = !state.isSending,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text(stringResource(R.string.blubber_new_chat_discard), color = studAppColors().dangerOnSurface)
                }
            }
        }
    }

    if (state.confirmsDiscard) {
        BlubberDiscardDialog(onConfirm = viewModel::discard, onDismiss = viewModel::cancelDiscard)
    }
}

/** Says what discarding cannot undo: the API has no way to delete a chat. */
@Composable
private fun BlubberDiscardDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.blubber_new_chat_discard_title)) },
        text = { Text(stringResource(R.string.blubber_new_chat_discard_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.blubber_new_chat_discard_confirm), color = studAppColors().dangerOnSurface)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.blubber_channel_editing_cancel)) }
        },
    )
}

/**
 * The chosen people, the search and its hits; a hit is chosen or unchosen by a
 * tap. Once the people are invited only their names show.
 */
@Composable
private fun BlubberPeopleSection(
    state: BlubberNewChatUiState,
    searchText: String,
    onSearchChange: (String) -> Unit,
    onToggle: (UserProfile) -> Unit,
    onRemove: (UserProfile) -> Unit,
) {
    BlubberFormSection(header = stringResource(R.string.blubber_new_chat_people)) {
        if (state.chosen.isNotEmpty()) {
            BlubberChosenChips(
                names = state.chosen.map { it.fullName },
                removeLabel = stringResource(R.string.blubber_new_chat_remove),
                onRemove = { index: Int -> onRemove(state.chosen[index]) }.takeUnless { state.invited },
            )
        }
        if (state.invited) return@BlubberFormSection
        if (state.chosen.isNotEmpty()) BlubberFormDivider()
        StudAppSearchField(
            text = searchText,
            onTextChange = onSearchChange,
            placeholder = stringResource(R.string.blubber_new_chat_search),
            clearContentDescription = stringResource(R.string.blubber_search_clear),
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
        )
        state.candidates.forEach { person ->
            BlubberFormDivider()
            StudAppListRow(
                title = person.fullName,
                isNavigable = false,
                isSelected = state.chosen.any { it.id == person.id },
                onClick = { onToggle(person) },
            )
        }
    }
}

private const val MIN_MESSAGE_LINES = 3
private const val MAX_MESSAGE_LINES = 8
