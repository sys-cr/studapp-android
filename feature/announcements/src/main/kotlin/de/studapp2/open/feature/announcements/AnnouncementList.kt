// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppSelectionToggle
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.htmlToPlainText
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Initial visible row count per cluster before "Mehr laden". Matches iOS. */
private const val CLUSTER_INITIAL_LIMIT = 4

/**
 * The clusters as on iOS: "Hochschulweit" first, then one per course, each a
 * header with up to [CLUSTER_INITIAL_LIMIT] cards and a "Mehr laden" row for
 * the rest. A search shows every match. Cards sit 8 dp apart, clusters 16 dp.
 */
@Composable
internal fun AnnouncementClusterList(
    shown: List<Announcement>,
    titles: Map<String, String>,
    searching: Boolean,
    selection: FeedSelection,
    onOpen: (Announcement) -> Unit,
) {
    val globalTitle = stringResource(R.string.announcements_cluster_global)
    val unknownTitle = stringResource(R.string.announcements_cluster_unknown_course)
    val clusters = remember(shown, titles) { clusterAnnouncements(shown, titles, globalTitle, unknownTitle) }
    val expanded = remember { mutableStateListOf<String>() }
    // In selection mode the edit bar sits above the tab bar and takes its inset.
    val bottom = if (selection.active) Spacing.l else Spacing.l + bottomBarInset()
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Spacing.l, end = Spacing.l, top = Spacing.l, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        clusters.forEachIndexed { index, cluster ->
            item(key = "h-${cluster.id}") {
                // Clusters are 16 dp apart: the list's 8 dp plus 8 dp here.
                ClusterHeader(
                    title = cluster.title,
                    isGlobal = cluster.isGlobal,
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else Spacing.s),
                )
            }
            val cropped = !searching && cluster.id !in expanded
            val visible = if (cropped) cluster.items.take(CLUSTER_INITIAL_LIMIT) else cluster.items
            items(visible, key = { it.id }) { item ->
                AnnouncementRow(
                    item = item,
                    selection = selection,
                    onClick = { if (selection.active) selection.toggle(item.id) else onOpen(item) },
                )
            }
            if (visible.size < cluster.items.size) {
                item(key = "more-${cluster.id}") { LoadMoreRow(onClick = { expanded.add(cluster.id) }) }
            }
        }
    }
}

/** Cluster header: brand glyph (columns for the university, cap for a course) and the title. */
@Composable
private fun ClusterHeader(title: String, isGlobal: Boolean, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Row(
        modifier.fillMaxWidth().defaultMinSize(minHeight = CLUSTER_HEADER_MIN_HEIGHT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(
            if (isGlobal) Icons.Default.AccountBalance else Icons.Default.School,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** iOS: 60 % of the 44 pt hit target. */
private val CLUSTER_HEADER_MIN_HEIGHT = 26.dp

/** Solid brand row revealing the rest of a cropped cluster (iOS: ellipsis circle, white label). */
@Composable
private fun LoadMoreRow(onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HitTarget.minimum)
            .clip(RoundedCornerShape(Radius.listRow))
            .background(colors.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m, vertical = Spacing.s + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(Icons.Outlined.Pending, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(
            stringResource(R.string.announcements_load_more),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
    }
}

/**
 * One announcement, like the iOS `AnnouncementListRow`. In selection mode a
 * check circle sits in front of the card and a tap toggles it. Screen readers
 * hear the topic, read or unread, and the text.
 */
@Composable
private fun AnnouncementRow(item: Announcement, selection: FeedSelection, onClick: () -> Unit) {
    val snippet = remember(item.content) { htmlToPlainText(item.content).trim() }
    val status = stringResource(if (item.isRead) R.string.announcement_read else R.string.announcement_unread)
    val openLabel = stringResource(UiR.string.ui_a11y_open_announcement)
    val isSelected = item.id in selection.selected
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = if (selection.active) null else openLabel,
                role = Role.Button,
                onClick = onClick,
            )
            .clearAndSetSemantics {
                contentDescription = listOf(item.title, snippet).filter { it.isNotEmpty() }.joinToString(". ")
                stateDescription = status
                if (selection.active) selected = isSelected
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        if (selection.active) StudAppSelectionToggle(isSelected = isSelected)
        WidgetCard(
            cornerRadius = Radius.listRow,
            shadowElevation = 2.dp,
            contentPadding = PaddingValues(horizontal = Spacing.m, vertical = Spacing.s + 2.dp),
            modifier = Modifier.weight(1f).defaultMinSize(minHeight = HitTarget.minimum),
        ) {
            AnnouncementRowBody(item = item, snippet = snippet)
        }
    }
}

/** Dot (a clear spacer once read), topic, text snippet, relative time, chevron. */
@Composable
private fun AnnouncementRowBody(item: Announcement, snippet: String) {
    val colors = studAppColors()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        // Unread shows twice, as dot and semibold topic, so it never rests on colour alone.
        Box(
            Modifier
                .padding(top = 7.dp)
                .size(8.dp)
                .background(if (item.isRead) Color.Transparent else colors.accent, CircleShape),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.SemiBold,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (snippet.isNotEmpty()) {
                Text(
                    text = snippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StudAppRelativeTimestamp(epochSeconds = item.mkdate)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = CHEVRON_ALPHA),
            modifier = Modifier.padding(top = 3.dp).size(18.dp),
        )
    }
}

/** iOS draws the chevron in the tertiary label colour, a dimmed secondary. */
private const val CHEVRON_ALPHA = 0.6f
