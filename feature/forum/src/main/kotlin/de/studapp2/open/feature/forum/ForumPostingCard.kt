// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.forum.ForumMarkup
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumReactionTally
import de.studapp2.open.core.domain.forum.ForumReactions
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** An entry of the long-press menu, offered to screen readers as an action too. */
private class PostingMenuEntry(val icon: ImageVector, val label: String, val run: () -> Unit)

/**
 * One posting: author, time, body, reactions and "quote". A long press offers
 * reporting it and hiding its author, as in the chat.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ForumPostingCard(
    item: ForumPostingItem,
    canReply: Boolean,
    canReport: Boolean,
    actions: ForumPostingActions,
) {
    val colors = studAppColors()
    val posting = item.posting
    val entries = menuEntries(item, canReply, canReport, actions)
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        StudAppRimSurface(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {},
                    onLongClickLabel = stringResource(R.string.forum_posting_menu),
                    onLongClick = { menuOpen = entries.isNotEmpty() },
                )
                .semantics {
                    customActions = entries.map { entry ->
                        CustomAccessibilityAction(entry.label) {
                            entry.run()
                            true
                        }
                    }
                }
                .testTag("forum.posting.${posting.id}"),
        ) {
            Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        posting.shownAuthor(
                            anonymous = stringResource(R.string.forum_anonymous),
                            unknown = stringResource(R.string.forum_unknown_author),
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(Spacing.s))
                    Text(
                        forumTimeText(posting.mkdate),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                PostingBody(posting)
                PostingFooter(item, canReply, actions)
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            entries.forEach { entry ->
                StudAppMenuItem(
                    icon = entry.icon,
                    text = entry.label,
                    onClick = {
                        menuOpen = false
                        entry.run()
                    },
                )
            }
        }
    }
}

@Composable
private fun menuEntries(
    item: ForumPostingItem,
    canReply: Boolean,
    canReport: Boolean,
    actions: ForumPostingActions,
): List<PostingMenuEntry> {
    val quote = stringResource(R.string.forum_quote)
    val report = stringResource(UiR.string.ui_ugc_report)
    val hide = stringResource(UiR.string.ui_ugc_hide_person)
    return buildList {
        if (canReply) add(PostingMenuEntry(Icons.Filled.FormatQuote, quote) { actions.onQuote(item.posting) })
        if (canReport && !item.isOwn) {
            add(PostingMenuEntry(Icons.Filled.Flag, report) { actions.onReport(item.posting) })
        }
        if (item.canHide) {
            add(PostingMenuEntry(Icons.Filled.VisibilityOff, hide) { actions.onHideAuthor(item.posting) })
        }
    }
}

/** The body through the allow-list rich text, quotations set apart by a bar. */
@Composable
private fun PostingBody(posting: ForumPosting) {
    val colors = studAppColors()
    val parts = remember(posting.bodyHtml) { ForumMarkup.parts(posting.bodyHtml) }
    if (parts.isEmpty()) {
        Text(
            stringResource(R.string.forum_posting_no_text),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
    }
    parts.forEach { part ->
        val text: @Composable (Modifier) -> Unit = { modifier ->
            StudAppRichText(
                html = part.html,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = if (part.isQuote) colors.onSurfaceVariant else colors.onBackground,
                ),
                linkColor = colors.accentOnSoft,
                modifier = modifier,
            )
        }
        if (part.isQuote) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(
                    Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(colors.accent, RoundedCornerShape(percent = 50)),
                )
                text(Modifier.padding(start = Spacing.m))
            }
        } else {
            text(Modifier)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostingFooter(item: ForumPostingItem, canReply: Boolean, actions: ForumPostingActions) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.Center,
    ) {
        item.tallies.forEach { tally ->
            ReactionChip(tally) { actions.onToggleReaction(item.posting, tally.emoji) }
        }
        ReactionPicker { actions.onToggleReaction(item.posting, it) }
        if (canReply) {
            TextButton(onClick = { actions.onQuote(item.posting) }) {
                Icon(Icons.Filled.FormatQuote, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(Spacing.xs))
                Text(stringResource(R.string.forum_quote))
            }
        }
    }
}

/** An emoji with its count; on while the reader placed it. */
@Composable
private fun ReactionChip(tally: ForumReactionTally, onToggle: () -> Unit) {
    val colors = studAppColors()
    val spoken = pluralStringResource(R.plurals.forum_reactions_a11y, tally.count, tally.emoji, tally.count)
    val shape = RoundedCornerShape(percent = 50)
    Row(
        Modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(if (tally.isMine) colors.accentSoft else colors.background)
            .toggleable(value = tally.isMine, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${tally.emoji} ${tally.count}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (tally.isMine) FontWeight.Bold else FontWeight.Normal,
            color = if (tally.isMine) colors.accentOnSoft else colors.onBackground,
            modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
        )
    }
}

@Composable
private fun ReactionPicker(onPick: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Outlined.AddReaction,
                contentDescription = stringResource(R.string.forum_reaction_add),
                tint = studAppColors().onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ForumReactions.defaultEmojis.forEach { emoji ->
                DropdownMenuItem(
                    text = { Text(emoji, style = MaterialTheme.typography.titleLarge) },
                    onClick = {
                        expanded = false
                        onPick(emoji)
                    },
                )
            }
        }
    }
}
