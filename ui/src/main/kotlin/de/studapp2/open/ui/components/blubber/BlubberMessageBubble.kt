// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors

/** Delivery state shown on a message the user wrote. */
enum class BlubberSendState {
    /** Confirmed by the server. */
    Sent,

    /** Queued or in flight. */
    Sending,

    /** Rejected for good; the user decides what happens next. */
    Failed,
}

/**
 * Localised wording a bubble needs.
 *
 * @property sending Shown while a message is queued or in flight.
 * @property failed Shown when the server rejected the message for good.
 * @property retry Action that queues a rejected message again.
 * @property discard Action that drops a rejected message.
 */
data class BlubberBubbleLabels(
    val sending: String,
    val failed: String,
    val retry: String,
    val discard: String,
)

/**
 * A single chat message. Messages the user wrote sit right on the accent
 * colour, everyone else's sit left on the neutral surface. The delivery state
 * is icon **and** wording, never colour alone.
 *
 * @param authorName Who wrote it; null on the user's own messages.
 * @param timestampText Localised time of the message.
 * @param isOwn Whether the user wrote it.
 * @param labels Localised wording for the delivery states and their actions.
 * @param modifier Layout modifier.
 * @param sendState Delivery state; only shown on the user's own messages.
 * @param onRetry Queues a rejected message again.
 * @param onDiscard Drops a rejected message.
 * @param avatar Author picture, shown left of other people's messages.
 * @param media Pictures that belong to the message.
 * @param body The message itself, rendered by the caller.
 */
@Composable
fun BlubberMessageBubble(
    authorName: String?,
    timestampText: String,
    isOwn: Boolean,
    labels: BlubberBubbleLabels,
    modifier: Modifier = Modifier,
    sendState: BlubberSendState = BlubberSendState.Sent,
    onRetry: (() -> Unit)? = null,
    onDiscard: (() -> Unit)? = null,
    avatar: (@Composable () -> Unit)? = null,
    media: (@Composable () -> Unit)? = null,
    body: @Composable () -> Unit,
) {
    val colors = studAppColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs),
        horizontalArrangement = if (isOwn) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (!isOwn && avatar != null) {
            avatar()
            Spacer(Modifier.width(Spacing.s))
        }
        Column(
            modifier = Modifier.widthIn(max = MAX_BUBBLE_WIDTH.dp),
            horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (!isOwn && authorName != null) {
                Text(
                    text = authorName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.card))
                    .background(if (isOwn) colors.accent else colors.backgroundSecondary)
                    .padding(horizontal = Spacing.m, vertical = Spacing.s),
            ) {
                // The bubble owns the colour its text has to be readable in;
                // white on the accent clears the minimum in both themes, and a
                // caller that forgets it would fall back to something that does
                // not.
                CompositionLocalProvider(
                    LocalContentColor provides if (isOwn) Color.White else colors.onBackground,
                ) {
                    body()
                }
            }
            if (media != null) media()
            BlubberBubbleFooter(
                timestampText = timestampText,
                isOwn = isOwn,
                sendState = sendState,
                labels = labels,
                onRetry = onRetry,
                onDiscard = onDiscard,
            )
        }
    }
}

@Composable
private fun BlubberBubbleFooter(
    timestampText: String,
    isOwn: Boolean,
    sendState: BlubberSendState,
    labels: BlubberBubbleLabels,
    onRetry: (() -> Unit)?,
    onDiscard: (() -> Unit)?,
) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = timestampText,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
        if (isOwn && sendState != BlubberSendState.Sent) {
            Spacer(Modifier.width(Spacing.xs))
            BlubberSendStateBadge(sendState, labels)
        }
    }
    if (sendState == BlubberSendState.Failed) {
        // Side by side until the type size makes the two words too wide to sit
        // next to each other; then they stack rather than break mid-word.
        val layout: @Composable (@Composable () -> Unit) -> Unit = if (isLargeTextScale()) {
            { content -> Column(horizontalAlignment = Alignment.End) { content() } }
        } else {
            { content -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) { content() } }
        }
        layout {
            if (onRetry != null) TextButton(onClick = onRetry) { Text(labels.retry) }
            if (onDiscard != null) {
                TextButton(onClick = onDiscard) {
                    Text(labels.discard, color = colors.dangerOnSurface)
                }
            }
        }
    }
}

@Composable
private fun BlubberSendStateBadge(sendState: BlubberSendState, labels: BlubberBubbleLabels) {
    val colors = studAppColors()
    val failed = sendState == BlubberSendState.Failed
    val text = if (failed) labels.failed else labels.sending
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = text },
    ) {
        Icon(
            imageVector = if (failed) Icons.Filled.ErrorOutline else Icons.Filled.Schedule,
            contentDescription = null,
            tint = if (failed) colors.dangerOnSurface else colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(Spacing.xxs))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (failed) colors.dangerOnSurface else colors.onSurfaceVariant,
        )
    }
}

/**
 * Round picture of a message author, falling back to their initials. The
 * picture is only loaded when the caller allows its address – a picture from
 * anywhere else would tell a third party who read the message and when.
 *
 * @param name Author name the initials come from.
 * @param modifier Layout modifier.
 * @param image Loaded picture; null falls back to the initials.
 */
@Composable
fun BlubberPersonAvatar(
    name: String?,
    modifier: Modifier = Modifier,
    image: (@Composable () -> Unit)? = null,
) {
    val colors = studAppColors()
    Box(
        modifier = modifier
            .size(AVATAR_SIZE.dp)
            .clip(CircleShape)
            .background(colors.accentSoft),
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            image()
        } else {
            Text(
                text = initials(name),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.accentOnSoft,
            )
        }
    }
}

/** Up to two letters from the name; an empty name reads as a neutral mark. */
private fun initials(name: String?): String {
    val parts = name?.trim()?.split(Regex("\\s+")).orEmpty().filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "?"
    return parts.take(2).joinToString("") { it.first().uppercase() }
}

private const val MAX_BUBBLE_WIDTH = 280
private const val AVATAR_SIZE = 32
