// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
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
 * is icon **and** wording, never colour alone. The bubble brings no outer
 * spacing; the timeline places it.
 *
 * The whole message is one element for screen readers; what a long press
 * offers is reachable through [accessibilityActions] as well.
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
 * @param accessibilityActions The long-press actions, offered to screen readers.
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
    accessibilityActions: List<CustomAccessibilityAction> = emptyList(),
    body: @Composable () -> Unit,
) {
    // The initials would shrink to an ellipsis at large type; the author's
    // name sits above the bubble anyway, so the avatar steps aside there.
    val showsAvatar = !isOwn && avatar != null && !isLargeTextScale()
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (isOwn) Spacer(Modifier.width(Spacing.xxl))
        if (showsAvatar) {
            avatar?.invoke()
            Spacer(Modifier.width(Spacing.s))
        }
        Column(
            modifier = Modifier.weight(1f).bubbleActions(accessibilityActions),
            horizontalAlignment = if (isOwn) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (!isOwn && authorName != null) BlubberAuthorLine(authorName)
            BlubberBubbleSurface(isOwn, body)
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
        if (!isOwn) Spacer(Modifier.width(Spacing.xxl))
    }
}

/** One element for screen readers, with the long-press actions as its own. */
private fun Modifier.bubbleActions(actions: List<CustomAccessibilityAction>): Modifier =
    semantics(mergeDescendants = true) {
        if (actions.isNotEmpty()) customActions = actions
    }

@Composable
private fun BlubberAuthorLine(authorName: String) {
    Text(
        text = authorName,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = studAppColors().onSurfaceVariant,
    )
}

@Composable
private fun BlubberBubbleSurface(isOwn: Boolean, body: @Composable () -> Unit) {
    val colors = studAppColors()
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.card))
            .background(if (isOwn) colors.accent else colors.backgroundSecondary)
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
    ) {
        // The bubble owns the colour its text has to be readable in; white on
        // the accent clears the minimum in both themes, and a caller that
        // forgets it would fall back to something that does not.
        CompositionLocalProvider(
            LocalContentColor provides if (isOwn) Color.White else colors.onBackground,
            LocalTextStyle provides MaterialTheme.typography.bodyLarge,
        ) {
            body()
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
        // Side by side until the type size makes the two too wide to sit next
        // to each other; then they stack rather than break mid-word.
        val layout: @Composable (@Composable () -> Unit) -> Unit = if (isLargeTextScale()) {
            { content -> Column(horizontalAlignment = Alignment.End) { content() } }
        } else {
            { content -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) { content() } }
        }
        layout {
            if (onRetry != null) {
                BlubberBorderedButton(labels.retry, Icons.Filled.Refresh, colors.accentOnSoft, onRetry)
            }
            if (onDiscard != null) {
                BlubberBorderedButton(labels.discard, Icons.Outlined.Delete, colors.dangerOnSurface, onDiscard)
            }
        }
    }
}

/** A small button on a light wash of its own colour, lettering in that colour. */
@Composable
private fun BlubberBorderedButton(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = tint.copy(alpha = WASH_ALPHA), contentColor = tint),
        contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.xs),
        modifier = Modifier.heightIn(min = SMALL_BUTTON_HEIGHT),
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(Spacing.xs))
        Text(text = label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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
            imageVector = if (failed) Icons.Filled.Error else Icons.Outlined.Schedule,
            contentDescription = null,
            tint = if (failed) colors.dangerOnSurface else colors.onSurfaceVariant,
            modifier = Modifier.size(13.dp),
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
 * @param imageUrl Address of the picture, already cleared by the caller; it
 *   covers the initials once loaded.
 */
@Composable
fun BlubberPersonAvatar(
    name: String?,
    modifier: Modifier = Modifier,
    image: (@Composable () -> Unit)? = null,
    imageUrl: String? = null,
) {
    val colors = studAppColors()
    Box(
        modifier = modifier
            .size(BLUBBER_AVATAR_SIZE)
            .clip(CircleShape)
            .background(colors.accentSoft)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials(name),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accent,
            maxLines = 1,
        )
        // The picture covers the initials once it is there; until then, or
        // when it never arrives, the initials stand in.
        image?.invoke()
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** First and last name's initial; an empty name reads as a neutral mark. */
internal fun initials(name: String?): String {
    val parts = name?.trim()?.split(Regex("\\s+")).orEmpty().filter { it.firstOrNull()?.isLetter() == true }
    if (parts.isEmpty()) return "?"
    val letters = listOfNotNull(parts.first(), parts.drop(1).lastOrNull()).map { it.first() }
    return letters.joinToString("").uppercase()
}

/** Diameter of an author picture. */
private val BLUBBER_AVATAR_SIZE = 28.dp

private const val WASH_ALPHA = 0.15f
private val SMALL_BUTTON_HEIGHT = 32.dp
