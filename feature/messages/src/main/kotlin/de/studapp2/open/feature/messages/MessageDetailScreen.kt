// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.StudIpBody
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHidePersonDialog
import de.studapp2.open.ui.components.StudAppLoadingIndicator
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.contentReporter
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** The message body as the detail knows it: being fetched, failed, or the HTML. */
sealed interface MessageBodyState {
    data object Loading : MessageBodyState

    data object Failed : MessageBodyState

    data class Loaded(val html: String) : MessageBodyState
}

/**
 * Message detail, the twin of the iOS `MessageDetailView`: back to the list,
 * the title "Nachricht" and, for someone else's message, a menu with report
 * and hide. Subject and time as the hero, then the body, fetched live (bodies
 * are never cached). Reply and forward are round buttons in the corner.
 * Opening the message marks it read.
 */
@Composable
fun MessageDetailScreen(
    messageId: String,
    viewModel: MessagesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onCompose: ((ComposePrefill) -> Unit)? = null,
) {
    val message by remember(viewModel, messageId) { viewModel.messageFlow(messageId) }
        .collectAsStateWithLifecycle(initialValue = null)
    val reportTo by viewModel.reportTo.collectAsStateWithLifecycle()
    var confirmHide by rememberSaveable(messageId) { mutableStateOf(false) }
    var body by remember(messageId) { mutableStateOf<MessageBodyState>(MessageBodyState.Loading) }
    LaunchedEffect(messageId) { viewModel.markRead(messageId) }
    var attempt by remember(messageId) { mutableIntStateOf(0) }
    LaunchedEffect(messageId, attempt) {
        body = MessageBodyState.Loading
        body = viewModel.fetchBody(messageId)?.let { MessageBodyState.Loaded(it) } ?: MessageBodyState.Failed
    }

    val report = contentReporter(reportTo)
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
    val moderate = shown != null && viewModel.canModerate(shown)
    MessageDetailContent(
        message = shown,
        // Someone else's message names its sender; the user's own does not.
        sender = shown?.senderName?.takeIf { moderate && it.isNotBlank() },
        body = body,
        actions = MessageDetailActions(
            onBack = onBack,
            onReply = replyAction(moderate, onCompose),
            onForward = forwardAction(body, onCompose),
            onRetryBody = { attempt++ },
            onReport = reportAction(moderate && reportTo != null, report),
            onHideSender = if (moderate) ({ _ -> confirmHide = true }) else null,
        ),
        modifier = modifier,
    )
}

/** "Reply" only to someone else's message; the user's own would come back to them. */
private fun replyAction(fromSomeoneElse: Boolean, onCompose: ((ComposePrefill) -> Unit)?): ((Message) -> Unit)? {
    if (onCompose == null || !fromSomeoneElse) return null
    return { message -> onCompose(ComposePrefill.reply(message)) }
}

private fun reportAction(possible: Boolean, report: (ContentReport.Item) -> Unit): ((Message) -> Unit)? {
    if (!possible) return null
    return { message -> report(ContentReport.Item(ContentReport.Kind.MESSAGE, message.id, null, message.mkdate)) }
}

/** "Forward" only once the text is there: a forward without it would send an empty message. */
private fun forwardAction(body: MessageBodyState, onCompose: ((ComposePrefill) -> Unit)?): ((Message) -> Unit)? {
    if (onCompose == null || body !is MessageBodyState.Loaded) return null
    return { message -> onCompose(ComposePrefill.forward(message, body.html.plain())) }
}

private fun String.plain(): String = htmlToPlainText(StudIpBody.toHtml(this)).trim()

/** Callbacks of the detail; a null one hides its control. */
class MessageDetailActions(
    val onBack: () -> Unit,
    val onReply: ((Message) -> Unit)? = null,
    val onForward: ((Message) -> Unit)? = null,
    val onReport: ((Message) -> Unit)? = null,
    val onHideSender: ((Message) -> Unit)? = null,
    val onRetryBody: (() -> Unit)? = null,
)

/** Stateless detail; previews and snapshots pass a fixed message and body state. */
@Composable
fun MessageDetailContent(
    message: Message?,
    body: MessageBodyState,
    actions: MessageDetailActions,
    modifier: Modifier = Modifier,
    sender: String? = null,
) {
    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                StudAppMainNavBar(
                    title = stringResource(R.string.message_detail_title),
                    leading = {
                        StudAppBackButton(
                            title = stringResource(R.string.messages_title),
                            contentDescription = stringResource(R.string.message_back),
                            onClick = actions.onBack,
                        )
                    },
                    trailing = { if (message != null) ModerationMenu(message, actions) },
                )
                if (message != null) MessageDetailBody(message, sender, body, actions.onRetryBody)
            }
            if (message != null) {
                ActionButtons(
                    message = message,
                    actions = actions,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = Spacing.l, bottom = bottomBarInset() + Spacing.s),
                )
            }
        }
    }
}

/** "Nachricht melden" and "Person ausblenden"; nothing when neither applies (own message). */
@Composable
private fun ModerationMenu(message: Message, actions: MessageDetailActions) {
    if (actions.onReport == null && actions.onHideSender == null) return
    StudAppHeaderActionMenu(contentDescription = stringResource(R.string.message_menu)) { dismiss ->
        actions.onReport?.let { report ->
            StudAppMenuItem(Icons.Outlined.Feedback, stringResource(R.string.message_report), {
                dismiss()
                report(message)
            })
        }
        actions.onHideSender?.let { hide ->
            StudAppMenuItem(Icons.Outlined.VisibilityOff, stringResource(R.string.message_hide_sender), {
                dismiss()
                hide(message)
            })
        }
    }
}

@Composable
private fun MessageDetailBody(message: Message, sender: String?, body: MessageBodyState, onRetry: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.l)
            // Room to scroll the text clear of the round buttons and the tab bar.
            .padding(bottom = bottomBarInset() + FAB_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        MessageHero(message, sender)
        when (body) {
            MessageBodyState.Loading -> StudAppLoadingIndicator(
                title = stringResource(R.string.message_body_loading),
                modifier = Modifier.padding(top = Spacing.m),
            )
            MessageBodyState.Failed -> BodyError(onRetry)
            is MessageBodyState.Loaded -> SelectionContainer {
                StudAppRichText(
                    html = StudIpBody.toHtml(body.html),
                    style = MaterialTheme.typography.bodyLarge.copy(color = studAppColors().onBackground),
                    linkColor = studAppColors().accent,
                )
            }
        }
    }
}

/** The body could not be fetched; [onRetry] asks for it again. */
@Composable
private fun BodyError(onRetry: (() -> Unit)?) {
    Column {
        Text(
            text = stringResource(R.string.message_body_error),
            style = MaterialTheme.typography.labelMedium,
            color = studAppColors().onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.m),
        )
        if (onRetry != null) {
            TextButton(onClick = onRetry) {
                Text(stringResource(R.string.messages_retry), color = studAppColors().accentOnSoft)
            }
        }
    }
}

private val FAB_CLEARANCE = 120.dp

/**
 * Subject (title size, semibold, a heading), the sender with a person glyph,
 * clock and relative time, then a hairline.
 */
@Composable
private fun MessageHero(message: Message, sender: String?) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            text = message.subject.ifBlank { stringResource(R.string.message_no_subject) },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        if (sender != null) {
            val fromLabel = stringResource(R.string.message_from_a11y, sender)
            MetadataRow(Icons.Outlined.Person, Modifier.clearAndSetSemantics { contentDescription = fromLabel }) {
                Text(sender, style = MaterialTheme.typography.bodySmall, color = colors.onBackground)
            }
        }
        MetadataRow(Icons.Outlined.Schedule) {
            StudAppRelativeTimestamp(epochSeconds = message.mkdate)
        }
        HorizontalDivider(modifier = Modifier.padding(top = Spacing.xs), color = colors.separator)
    }
}

/** A small tertiary glyph followed by one line of metadata. */
@Composable
private fun MetadataRow(icon: ImageVector, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = studAppColors()
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = TERTIARY_ALPHA),
            modifier = Modifier.size(14.dp),
        )
        content()
    }
}

/** iOS draws the clock in the tertiary label colour, a dimmed secondary. */
private const val TERTIARY_ALPHA = 0.6f

/**
 * Forward (48 dp, light surface with a brand rim) above reply (56 dp, brand
 * fill): reply is the primary action and sits nearest the thumb. Reply needs
 * a known sender; forward needs the message's text.
 */
@Composable
private fun ActionButtons(message: Message, actions: MessageDetailActions, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        actions.onForward?.let { forward ->
            RoundActionButton(
                icon = Icons.AutoMirrored.Filled.Forward,
                label = stringResource(R.string.message_forward_a11y),
                size = 48.dp,
                iconSize = 22.dp,
                container = colors.backgroundSecondary,
                content = colors.accent,
                rim = colors.accent.copy(alpha = FORWARD_RIM_ALPHA),
                onClick = { forward(message) },
            )
        }
        val reply = actions.onReply
        if (reply != null && !message.senderId.isNullOrBlank()) {
            RoundActionButton(
                icon = Icons.AutoMirrored.Filled.Reply,
                label = stringResource(R.string.message_reply_a11y),
                size = 56.dp,
                iconSize = 26.dp,
                container = colors.accent,
                content = Color.White,
                rim = null,
                onClick = { reply(message) },
            )
        }
    }
}

private const val FORWARD_RIM_ALPHA = 0.30f

@Composable
private fun RoundActionButton(
    icon: ImageVector,
    label: String,
    size: Dp,
    iconSize: Dp,
    container: Color,
    content: Color,
    rim: Color?,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = container,
        contentColor = content,
        shadowElevation = if (rim == null) 6.dp else 4.dp,
        modifier = Modifier
            .size(size)
            .then(if (rim != null) Modifier.border(0.5.dp, rim, CircleShape) else Modifier)
            .semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(iconSize))
        }
    }
}
