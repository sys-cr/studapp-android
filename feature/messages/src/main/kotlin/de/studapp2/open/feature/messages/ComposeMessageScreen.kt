// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.ui.components.CoversBottomBar
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.first
import java.util.UUID

/**
 * Message composer, the twin of the iOS `MessageComposerView`: a bar with
 * "Abbrechen", the title and "Senden", then the grouped form with the
 * recipients ("An"), the subject and the message. Sending dims the form under
 * a progress card; a failure shows an alert; cancelling a changed draft asks
 * first. It closes itself once the message went out.
 */
@Composable
fun ComposeMessageScreen(
    viewModel: MessagesViewModel,
    prefill: ComposePrefill,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sendState by viewModel.sendState.collectAsStateWithLifecycle()
    val search by viewModel.recipientSearch.collectAsStateWithLifecycle()
    val query by viewModel.composeQuery.collectAsStateWithLifecycle()
    // Both survive a rotation, a theme change and the end of the process.
    val composerId = rememberSaveable(prefill) { UUID.randomUUID().toString() }
    val draft = rememberSaveable(prefill, saver = ComposeDraft.saver(prefill)) { ComposeDraft(prefill) }
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel, composerId) {
        viewModel.openComposer(composerId)
        viewModel.sentComposer.first { it == composerId }
        close()
    }
    ComposeMessageContent(
        draft = draft,
        recipients = RecipientSearchUi(
            query = query,
            state = search,
            onQueryChange = viewModel::setComposeQuery,
            onAdd = {
                draft.add(it)
                viewModel.setComposeQuery("")
            },
        ),
        sendState = sendState,
        callbacks = ComposeCallbacks(
            onClose = onClose,
            onSend = { viewModel.send(draft.recipients.map { it.id }, draft.subject, draft.body) },
            onDismissError = viewModel::resetSend,
        ),
        modifier = modifier,
    )
}

/** Composer callbacks, grouped for [ComposeMessageContent]. */
class ComposeCallbacks(
    val onClose: () -> Unit,
    val onSend: () -> Unit,
    val onDismissError: () -> Unit,
)

/** Stateless composer; previews and snapshots drive it with a fixed [draft] and [sendState]. */
@Composable
fun ComposeMessageContent(
    draft: ComposeDraft,
    recipients: RecipientSearchUi,
    sendState: SendState,
    callbacks: ComposeCallbacks,
    modifier: Modifier = Modifier,
) {
    CoversBottomBar()
    val sending = sendState == SendState.Sending
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val cancel = {
        if (draft.hasUnsavedText) confirmDiscard = true else callbacks.onClose()
    }
    // Back is cancel; while sending it is held, like the disabled iOS button.
    BackHandler { if (!sending) cancel() }

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(
                title = stringResource(draft.kind.titleRes()),
                leading = {
                    BarTextButton(stringResource(R.string.compose_cancel), enabled = !sending, onClick = cancel)
                },
                trailing = {
                    BarTextButton(
                        text = stringResource(R.string.compose_send),
                        enabled = draft.canSend(sending),
                        bold = true,
                        onClick = callbacks.onSend,
                    )
                },
            )
            ComposeForm(draft = draft, recipients = recipients)
        }
        if (sending) SendingOverlay()
    }
    if (confirmDiscard) {
        DiscardDialog(
            onDiscard = {
                confirmDiscard = false
                callbacks.onClose()
            },
            onKeep = { confirmDiscard = false },
        )
    }
    SendProblemDialog(sendState, onDismiss = callbacks.onDismissError)
}

private fun ComposeKind.titleRes(): Int = when (this) {
    ComposeKind.New -> R.string.compose_title_new
    ComposeKind.Reply -> R.string.compose_title_reply
    ComposeKind.Forward -> R.string.compose_title_forward
}

/** The three form sections; focus starts on the body for a reply, else on the recipient search. */
@Composable
private fun ComposeForm(draft: ComposeDraft, recipients: RecipientSearchUi) {
    val searchFocus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    val inspection = LocalInspectionMode.current
    LaunchedEffect(Unit) {
        // A still image has no caret; snapshots skip the focus.
        if (!inspection) (if (draft.kind == ComposeKind.Reply) bodyFocus else searchFocus).requestFocus()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = Spacing.l)
            .padding(top = Spacing.l, bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        RecipientSection(draft = draft, search = recipients, focusRequester = searchFocus)
        SubjectSection(draft = draft)
        BodySection(draft = draft, focusRequester = bodyFocus)
    }
}

/** Plain text action in the composer bar; dimmed when disabled (not by colour alone). */
@Composable
private fun BarTextButton(text: String, enabled: Boolean, onClick: () -> Unit, bold: Boolean = false) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = studAppColors().accent,
            modifier = Modifier.alpha(if (enabled) 1f else DISABLED_ALPHA),
        )
    }
}

private const val DISABLED_ALPHA = 0.5f

/** Dim layer with a progress card while the message goes out (iOS: black 15 %). */
@Composable
private fun SendingOverlay() {
    val label = stringResource(R.string.compose_sending)
    val colors = studAppColors()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = SENDING_DIM_ALPHA))
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .background(colors.backgroundSecondary, RoundedCornerShape(SENDING_CARD_RADIUS))
                .padding(Spacing.l),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (LocalInspectionMode.current) {
                CircularProgressIndicator(progress = { 0.7f }, color = colors.onSurfaceVariant)
            } else {
                CircularProgressIndicator(color = colors.onSurfaceVariant)
            }
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onBackground)
        }
    }
}

private const val SENDING_DIM_ALPHA = 0.15f
private val SENDING_CARD_RADIUS = Spacing.m + Spacing.xxs

/** "Entwurf verwerfen?" with a destructive "Verwerfen" and "Weiter schreiben". */
@Composable
private fun DiscardDialog(onDiscard: () -> Unit, onKeep: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text(stringResource(R.string.compose_discard_title)) },
        confirmButton = {
            TextButton(onClick = onDiscard) {
                Text(stringResource(R.string.compose_discard_confirm), color = studAppColors().dangerOnSurface)
            }
        },
        dismissButton = { TextButton(onClick = onKeep) { Text(stringResource(R.string.compose_discard_keep)) } },
    )
}

/** Says that the message was not sent, or that nobody knows whether it was; OK returns to the draft. */
@Composable
private fun SendProblemDialog(sendState: SendState, onDismiss: () -> Unit) {
    val (title, message) = when (sendState) {
        SendState.Idle, SendState.Sending -> return
        SendState.Error -> R.string.compose_error_title to R.string.compose_error_message
        SendState.Unconfirmed -> R.string.compose_unconfirmed_title to R.string.compose_unconfirmed_message
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.compose_error_ok)) } },
    )
}
