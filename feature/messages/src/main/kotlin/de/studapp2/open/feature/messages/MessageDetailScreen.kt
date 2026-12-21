// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.StudIpBody
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppHidePersonDialog
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.components.launchContentReport
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.filter
import de.studapp2.open.ui.R as UiR

@Composable
fun MessageDetailScreen(
    messageId: String,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onForward: ((subject: String, body: String) -> Unit)? = null,
) {
    val colors = studAppColors()
    val message by viewModel.messageFlow(messageId).collectAsStateWithLifecycle(initialValue = null)
    val sendState by viewModel.sendState.collectAsStateWithLifecycle()
    val reportAddress by viewModel.reportAddress.collectAsStateWithLifecycle()
    var confirmHide by remember(messageId) { mutableStateOf(false) }

    // Message bodies are never cached (privacy: data minimisation) – fetch the
    // body live when the detail opens.
    var liveBody by remember(messageId) { mutableStateOf<String?>(null) }
    var bodyLoading by remember(messageId) { mutableStateOf(true) }

    // Mark as read on open.
    LaunchedEffect(messageId) { viewModel.markRead(messageId) }
    // Whether a reply to this message went out while it was open. Kept here, not
    // in the shared ViewModel, so it cannot leak into another screen.
    var replySent by remember(messageId) { mutableStateOf(false) }
    LaunchedEffect(messageId) {
        viewModel.resetSend()
        viewModel.sent.filter { it == MessageSent.Reply }.collect { replySent = true }
    }
    LaunchedEffect(messageId) {
        bodyLoading = true
        liveBody = viewModel.fetchBody(messageId)
        bodyLoading = false
    }

    val context = LocalContext.current
    val shown = message
    if (confirmHide && shown != null) {
        StudAppHidePersonDialog(
            name = shown.senderName,
            onConfirm = {
                confirmHide = false
                viewModel.hideSender(shown)
                onBack()
            },
            onDismiss = { confirmHide = false },
        )
    }

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppBackButton(
                title = stringResource(R.string.messages_title),
                contentDescription = stringResource(R.string.message_back),
                onClick = onBack,
                modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
            )
            val m = message ?: return@Column
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset())
                    .padding(Spacing.l),
            ) {
                Text(
                    text = m.subject.ifBlank { stringResource(R.string.message_unknown_sender) },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onBackground,
                )
                m.senderName?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                // Clock glyph + relative time, then a hairline divider before the
                // body – mirrors the iOS message hero metadata treatment.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = Spacing.xs),
                ) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = null,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    StudAppRelativeTimestamp(epochSeconds = m.mkdate)
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = Spacing.m),
                    color = colors.separator,
                )

                MessageBodyCard(bodyLoading = bodyLoading, liveBody = liveBody)

                // Forward – carries the subject (Fwd: …) + quoted body into the
                // composer. Available even for system messages.
                if (onForward != null) {
                    ForwardButton(subject = m.subject, liveBody = liveBody, onForward = onForward)
                }

                // Someone else's message: report it to the institution, or hide
                // the sender on this device (parity with the chat).
                if (viewModel.canModerate(m)) {
                    MessageModerationRow(
                        canReport = reportAddress != null,
                        onReport = {
                            launchContentReport(
                                context = context,
                                address = reportAddress,
                                item = ContentReport.Item(ContentReport.Kind.MESSAGE, m.id, null, m.mkdate),
                            )
                        },
                        onHide = { confirmHide = true },
                    )
                }

                // Reply (write) – the composer is always available when the sender
                // is known (mirrors iOS, which opens the reply composer
                // unconditionally; the send path validates the message).
                Spacer(Modifier.height(Spacing.l))
                if (!m.senderId.isNullOrBlank()) {
                    ReplySection(
                        messageId = messageId,
                        subject = m.subject,
                        senderId = m.senderId!!,
                        sendState = sendState,
                        replySent = replySent,
                        onSend = viewModel::sendReply,
                    )
                }
            }
        }
    }
}

/** Renders the live message body (loading / error / HTML-stripped text). */
@Composable
private fun MessageBodyCard(bodyLoading: Boolean, liveBody: String?) {
    val colors = studAppColors()
    // Plain body, no card chrome (the hero already draws the divider above),
    // matching the iOS message detail.
    Column(Modifier.fillMaxWidth().padding(top = Spacing.m)) {
        when {
            bodyLoading -> Text(
                text = stringResource(R.string.message_body_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            liveBody == null -> Text(
                text = stringResource(R.string.message_body_error),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            // Parsed once per body (not per recomposition), with images dropped
            // instead of "OBJ" boxes and links that are tappable and reachable
            // for TalkBack.
            else -> SelectionContainer {
                StudAppRichText(
                    html = StudIpBody.toHtml(liveBody),
                    style = MaterialTheme.typography.bodyMedium.copy(color = colors.onBackground),
                    linkColor = colors.accent,
                )
            }
        }
    }
}

/** "Report" (only with a support address) and "Hide this person" for a received message. */
@Composable
private fun MessageModerationRow(canReport: Boolean, onReport: () -> Unit, onHide: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = Spacing.s), horizontalArrangement = Arrangement.End) {
        if (canReport) {
            TextButton(onClick = onReport) { Text(stringResource(UiR.string.ui_ugc_report)) }
        }
        TextButton(onClick = onHide) { Text(stringResource(UiR.string.ui_ugc_hide_person)) }
    }
}

/** Forwards the message into the composer with a Fwd: subject and quoted body. */
@Composable
private fun ForwardButton(
    subject: String,
    liveBody: String?,
    onForward: (subject: String, body: String) -> Unit,
) {
    val fwdPrefix = stringResource(R.string.message_forward_subject_prefix)
    Spacer(Modifier.height(Spacing.l))
    OutlinedButton(
        onClick = {
            val subj = if (subject.startsWith(fwdPrefix, ignoreCase = true)) subject else fwdPrefix + subject
            val quoted = liveBody?.let(::htmlToPlainText).orEmpty()
            onForward(subj, "\n\n---\n$quoted")
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.message_forward)) }
}

/** Reply text field + send button + send-state feedback. */
@Composable
private fun ReplySection(
    messageId: String,
    subject: String,
    senderId: String,
    sendState: SendState,
    replySent: Boolean,
    onSend: (recipientId: String, subject: String, body: String) -> Unit,
) {
    val colors = studAppColors()
    var replyText by remember(messageId) { mutableStateOf("") }
    val sending = sendState == SendState.Sending
    val subjectPrefix = stringResource(R.string.message_reply_subject_prefix)
    OutlinedTextField(
        value = replyText,
        onValueChange = { replyText = it },
        label = { Text(stringResource(R.string.message_reply_placeholder)) },
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
        enabled = !sending && !replySent,
    )
    Spacer(Modifier.height(Spacing.s))
    Button(
        onClick = {
            // De-duplicate the "Re: " prefix when the subject already
            // carries one (mirrors iOS reply-subject handling).
            val replySubject = if (subject.startsWith(
                    subjectPrefix,
                    ignoreCase = true,
                )
            ) {
                subject
            } else {
                subjectPrefix + subject
            }
            onSend(senderId, replySubject, replyText)
        },
        enabled = replyText.isNotBlank() && !sending && !replySent,
    ) {
        Text(stringResource(R.string.message_reply_send))
    }
    when {
        replySent -> Text(
            stringResource(R.string.message_reply_sent),
            style = MaterialTheme.typography.bodySmall,
            color = colors.accentOnSoft,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        sendState == SendState.Error -> Text(
            stringResource(R.string.message_reply_error),
            style = MaterialTheme.typography.bodySmall,
            color = colors.dangerOnSurface,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        else -> {}
    }
}
