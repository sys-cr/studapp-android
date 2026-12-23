// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors

/**
 * One conversation as a card. The kind of channel is carried three ways: icon,
 * tint and a spelled-out tag, so it never depends on colour alone.
 *
 * The card brings no outer spacing of its own; the list places it.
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
 * @param detailText Optional note next to the tag, e.g. "read only".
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
    val content = ChannelRowData(
        name = name,
        kind = kind,
        kindLabel = kindLabel,
        accent = accent,
        detailText = detailText,
        previewText = previewText,
        activityText = activityText,
        unreadCount = unreadCount,
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(studAppColors().backgroundSecondary)
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
    ) {
        // The kind's edge sits inside the card, inset from top and bottom.
        Box(
            Modifier
                .matchParentSize()
                .padding(start = Spacing.xxs, top = Spacing.s, bottom = Spacing.s),
        ) {
            Box(
                Modifier
                    .width(EDGE_WIDTH)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(Radius.card))
                    .background(accent),
            )
        }
        Box(
            Modifier
                .padding(Spacing.m)
                .defaultMinSize(minHeight = HitTarget.minimum),
        ) {
            if (isLargeTextScale()) ChannelRowStacked(content) else ChannelRowSideBySide(content)
        }
    }
}

/** What a channel card shows. */
private data class ChannelRowData(
    val name: String,
    val kind: BlubberChannelKind,
    val kindLabel: String,
    val accent: Color,
    val detailText: String?,
    val previewText: String?,
    val activityText: String?,
    val unreadCount: Int,
)

/** Tile left, text column in the middle, badge right. */
@Composable
private fun ChannelRowSideBySide(data: ChannelRowData) {
    Row(verticalAlignment = Alignment.Top) {
        BlubberKindTile(kind = data.kind, tint = data.accent)
        Spacer(Modifier.width(Spacing.m))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.Top) {
                ChannelTitle(data, Modifier.weight(1f))
                if (data.activityText != null) {
                    Spacer(Modifier.width(Spacing.s))
                    ChannelActivity(data.activityText, Modifier.padding(top = Spacing.xxs))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                BlubberKindTag(kind = data.kind, tint = data.accent, label = data.kindLabel)
                if (data.detailText != null) {
                    Spacer(Modifier.width(Spacing.s))
                    ChannelDetail(data.detailText)
                }
            }
            ChannelPreview(data)
        }
        if (data.unreadCount > 0) {
            Spacer(Modifier.width(Spacing.m))
            BlubberUnreadBadge(data.unreadCount)
        }
    }
}

/** Large type: one column, nothing truncates. */
@Composable
private fun ChannelRowStacked(data: ChannelRowData) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BlubberKindTag(kind = data.kind, tint = data.accent, label = data.kindLabel)
            Spacer(Modifier.weight(1f))
            if (data.unreadCount > 0) BlubberUnreadBadge(data.unreadCount)
        }
        ChannelTitle(data, Modifier)
        if (data.detailText != null) ChannelDetail(data.detailText)
        ChannelPreview(data)
        if (data.activityText != null) ChannelActivity(data.activityText, Modifier)
    }
}

@Composable
private fun ChannelTitle(data: ChannelRowData, modifier: Modifier) {
    Text(
        text = data.name,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = if (data.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
        maxLines = TITLE_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun ChannelActivity(text: String, modifier: Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = studAppColors().onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun ChannelDetail(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = studAppColors().onSurfaceVariant)
}

@Composable
private fun ChannelPreview(data: ChannelRowData) {
    val preview = data.previewText ?: return
    val colors = studAppColors()
    Text(
        text = preview,
        style = MaterialTheme.typography.bodySmall,
        color = if (data.unreadCount > 0) colors.onBackground else colors.onSurfaceVariant,
        maxLines = PREVIEW_LINES,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * Section header of the conversation list, one per kind. Like the card it
 * brings no horizontal spacing of its own.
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
            .padding(top = Spacing.l, bottom = Spacing.xs)
            .semantics(mergeDescendants = true) { heading() },
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = kind.icon,
                contentDescription = null,
                tint = kind.tint(),
                modifier = Modifier.size(15.dp),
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
            style = MaterialTheme.typography.labelSmall,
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
        Icon(imageVector = kind.icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/**
 * Icon and capsule carry the tint, the wording stays in the text colour:
 * tinted lettering on a 14 % wash of the same colour misses the contrast
 * minimum for two of the four kinds.
 */
@Composable
private fun BlubberKindTag(kind: BlubberChannelKind, tint: Color, label: String) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = SOFT_TINT_ALPHA))
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = kind.icon, contentDescription = null, tint = tint, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(Spacing.xxs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = studAppColors().onBackground,
        )
    }
}

/** A soft wash of the tint that keeps the lettering on it readable. */
private const val SOFT_TINT_ALPHA = 0.14f

private val EDGE_WIDTH = 4.dp
private const val TITLE_LINES = 3
private const val PREVIEW_LINES = 2
