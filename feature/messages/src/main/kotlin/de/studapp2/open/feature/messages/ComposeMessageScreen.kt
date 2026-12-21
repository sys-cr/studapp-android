// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.filter

/** New-message composer: recipient search → chips → subject + body → send. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposeMessageScreen(
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialRecipientId: String? = null,
    initialRecipientName: String? = null,
    initialSubject: String? = null,
    initialBody: String? = null,
) {
    val sendState by viewModel.sendState.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(onBack)
    LaunchedEffect(viewModel) {
        viewModel.resetSend()
        // Only a message sent from this composer closes it.
        viewModel.sent.filter { it == MessageSent.NewMessage }.collect { close() }
    }

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize().padding(bottom = bottomBarInset())) {
            StudAppBackButton(
                title = stringResource(R.string.compose_title),
                contentDescription = stringResource(R.string.message_back),
                onClick = onBack,
                modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
            )
            ComposeBody(
                viewModel = viewModel,
                sendState = sendState,
                initialRecipientId = initialRecipientId,
                initialRecipientName = initialRecipientName,
                initialSubject = initialSubject,
                initialBody = initialBody,
            )
        }
    }
}

/** Recipient chips + search + subject/body form. */
@Composable
private fun ComposeBody(
    viewModel: MessagesViewModel,
    sendState: SendState,
    initialRecipientId: String?,
    initialRecipientName: String?,
    initialSubject: String?,
    initialBody: String?,
) {
    val query by viewModel.composeQuery.collectAsStateWithLifecycle()
    val results by viewModel.recipientResults.collectAsStateWithLifecycle()
    // Multi-recipient: a removable list of selected recipients (chips).
    val recipients = remember {
        mutableStateListOf<UserProfile>().apply {
            initialRecipient(initialRecipientId, initialRecipientName)?.let { add(it) }
        }
    }
    var subject by remember { mutableStateOf(initialSubject ?: "") }
    var body by remember { mutableStateOf(initialBody ?: "") }
    // Forward mode prefills subject/body before a recipient is chosen – show the
    // compose fields right away so the carried-over content is visible/editable.
    val showFields = recipients.isNotEmpty() || hasPrefill(initialSubject, initialBody)

    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.l)) {
        // Selected recipients as removable chips (tap × to remove).
        if (recipients.isNotEmpty()) {
            RecipientChips(recipients = recipients, onRemove = { recipients.remove(it) })
        }
        RecipientSearch(
            viewModel = viewModel,
            query = query,
            results = results,
            recipients = recipients,
        )
        if (showFields) {
            ComposeFields(
                subject = subject,
                onSubjectChange = { subject = it },
                body = body,
                onBodyChange = { body = it },
                sendEnabled = sendEnabled(recipients, body, sendState),
                sendError = sendState == SendState.Error,
                onSend = { viewModel.send(recipients.map { it.id }, subject, body) },
            )
        }
    }
}

/** True when forward/reply carried subject or body content over. */
private fun hasPrefill(subject: String?, body: String?): Boolean = !subject.isNullOrEmpty() || !body.isNullOrEmpty()

/** Send is enabled only with a recipient, non-blank body, and no in-flight send. */
private fun sendEnabled(
    recipients: List<UserProfile>,
    body: String,
    sendState: SendState,
): Boolean = recipients.isNotEmpty() && body.isNotBlank() && sendState != SendState.Sending

/** Recipient search field + deduped result list; selecting a result adds it to [recipients]. */
@Composable
private fun RecipientSearch(
    viewModel: MessagesViewModel,
    query: String,
    results: List<UserProfile>,
    recipients: MutableList<UserProfile>,
) {
    // Stays visible so more recipients can be added.
    StudAppSearchField(
        text = query,
        onTextChange = viewModel::setComposeQuery,
        placeholder = stringResource(R.string.compose_recipient_hint),
        clearContentDescription = stringResource(R.string.compose_recipient_clear),
    )
    if (query.isNotBlank() && results.isNotEmpty()) {
        RecipientResults(
            results = results.filter { u -> recipients.none { it.id == u.id } },
            onSelect = {
                recipients.add(it)
                viewModel.setComposeQuery("")
            },
        )
    }
}

/** Builds the pre-selected recipient from forward/reply args, or null if not provided. */
private fun initialRecipient(id: String?, name: String?): UserProfile? {
    if (id == null || name == null) return null
    return UserProfile(
        id = id,
        username = "",
        fullName = name,
        firstName = "",
        lastName = "",
        email = null,
        avatarUrl = null,
        orgId = "",
    )
}

/** Removable chips for the currently selected recipients. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipientChips(recipients: List<UserProfile>, onRemove: (UserProfile) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        recipients.forEach { user ->
            InputChip(
                selected = false,
                onClick = { onRemove(user) },
                label = { Text(user.fullName) },
                trailingIcon = {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.compose_recipient_clear),
                        modifier = Modifier.height(16.dp),
                    )
                },
            )
        }
    }
}

/** Recipient search-result list; a tap adds the user to the recipients. */
@Composable
private fun RecipientResults(results: List<UserProfile>, onSelect: (UserProfile) -> Unit) {
    val colors = studAppColors()
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp)) {
        items(results, key = { it.id }) { user ->
            WidgetCard(
                modifier = Modifier.fillMaxWidth()
                    .padding(vertical = Spacing.xs)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.messages_compose_add_recipient_a11y),
                    ) { onSelect(user) },
            ) {
                Text(user.fullName, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground)
                user.email?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

/** Subject + body fields and the send button (with error feedback). */
@Composable
private fun ComposeFields(
    subject: String,
    onSubjectChange: (String) -> Unit,
    body: String,
    onBodyChange: (String) -> Unit,
    sendEnabled: Boolean,
    sendError: Boolean,
    onSend: () -> Unit,
) {
    Spacer(Modifier.height(Spacing.s))
    OutlinedTextField(
        value = subject,
        onValueChange = onSubjectChange,
        label = { Text(stringResource(R.string.compose_subject)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Spacing.s))
    OutlinedTextField(
        value = body,
        onValueChange = onBodyChange,
        label = { Text(stringResource(R.string.compose_body)) },
        minLines = 4,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Spacing.m))
    Button(onClick = onSend, enabled = sendEnabled) { Text(stringResource(R.string.compose_send)) }
    if (sendError) {
        Text(
            stringResource(R.string.message_reply_error),
            style = MaterialTheme.typography.bodySmall,
            color = studAppColors().dangerOnSurface,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}
