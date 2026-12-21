// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * One conversation as a card. The kind of channel is carried three ways – icon,
 * tint and a spelled-out tag – so it never depends on colour alone.
 *
 * @param name Channel name.
 * @param kind Kind of channel.
 * @param kindLabel Localised name of the kind, shown as a tag.
 * @param previewText First line of the newest message, if any.
 * @param activityText Localised "when", e.g. a relative time.
 * @param unreadCount Unread messages; zero hides the badge.
 * @param unreadLabel Localised unread wording for screen readers.
 * @param openLabel Localised action label for the tap.
 * @param onClick Opens the channel.
 * @param modifier Layout modifier.
 * @param detailText Optional second line, e.g. the course number.
 * @param tint Replaces the kind colour; a course keeps its own colour.
 */
@Composable
fun BlubberChannelRow(
    name: String,
    kind: BlubberChannelKind,
    kindLabel: String,
    previewText: String?,
    activityText: String?,
    unreadCount: Int,
    unreadLabel: String,
    openLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detailText: String? = null,
    tint: Color? = null,
) {
    val accent = tint ?: kind.tint()
    val spoken = listOfNotNull(
        name,
        kindLabel,
        detailText,
        previewText,
        activityText,
        unreadLabel.takeIf { unreadCount > 0 },
    ).joinToString(", ")
    WidgetCard(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l, vertical = Spacing.xs)
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        cornerRadius = Radius.listRow,
        contentPadding = PaddingValues(0.dp),
        shadowElevation = 2.dp,
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(accent),
            )
            BlubberChannelRowBody(
                name = name,
                kind = kind,
                kindLabel = kindLabel,
                accent = accent,
                detailText = detailText,
                previewText = previewText,
                activityText = activityText,
                unreadCount = unreadCount,
            )
        }
    }
}

@Composable
private fun BlubberChannelRowBody(
    name: String,
    kind: BlubberChannelKind,
    kindLabel: String,
    accent: Color,
    detailText: String?,
    previewText: String?,
    activityText: String?,
    unreadCount: Int,
) {
    val colors = studAppColors()
    Row(
        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
        verticalAlignment = Alignment.Top,
    ) {
        BlubberKindTile(kind = kind, tint = accent)
        Spacer(Modifier.width(Spacing.m))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            BlubberKindTag(kind = kind, tint = accent, label = kindLabel, detailText = detailText)
            if (previewText != null) {
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unreadCount > 0) colors.onBackground else colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(Spacing.s))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (activityText != null) {
                Text(
                    text = activityText,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            if (unreadCount > 0) BlubberUnreadBadge(unreadCount)
        }
    }
}

/**
 * Section header of the conversation list, one per kind.
 *
 * @param kind Kind the section groups.
 * @param title Localised section title.
 * @param modifier Layout modifier.
 * @param note Second line, used to spell out who can read the channels below.
 */
@Composable
fun BlubberChannelSectionHeader(
    kind: BlubberChannelKind,
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    val colors = studAppColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.l)
            .padding(top = Spacing.l, bottom = Spacing.xs)
            .semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = kind.icon,
                contentDescription = null,
                tint = kind.tint(),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(Spacing.xs))
            // The tint carries the kind on the icon and on the card edge; the
            // wording itself stays in the text colour, because tinted lettering
            // of this size misses the contrast minimum on several of the tints.
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
            )
        }
        if (note != null) {
            Text(text = note, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun BlubberUnreadBadge(count: Int) {
    val colors = studAppColors()
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.accent)
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

@Composable
private fun BlubberKindTile(kind: BlubberChannelKind, tint: Color) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(Radius.button))
            .background(tint.copy(alpha = SOFT_TINT_ALPHA)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = kind.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun BlubberKindTag(kind: BlubberChannelKind, tint: Color, label: String, detailText: String?) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(tint.copy(alpha = SOFT_TINT_ALPHA))
                .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector = kind.icon, contentDescription = null, tint = tint, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(Spacing.xxs))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
            )
        }
        if (detailText != null) {
            Spacer(Modifier.width(Spacing.s))
            Text(text = detailText, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

/** A soft wash of the tint that keeps the lettering on it readable. */
private const val SOFT_TINT_ALPHA = 0.14f
