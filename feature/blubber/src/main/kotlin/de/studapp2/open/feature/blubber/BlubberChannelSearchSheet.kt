// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.ui.components.FormSheetAction
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppFormSheetHeader
import de.studapp2.open.ui.components.StudAppSearchField
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Searches the messages of the open channel on the server and jumps to a hit.
 * The results are a view of the server's index, never stored.
 *
 * @param searchText Current term.
 * @param results Hits, newest first; null while the term is too short.
 * @param onSearchChange Called as the term changes.
 * @param onSelect Jumps to the chosen message.
 * @param onDismiss Closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BlubberChannelSearchSheet(
    searchText: String,
    results: List<BlubberComment>?,
    onSearchChange: (String) -> Unit,
    onSelect: (BlubberComment) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.background) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(SHEET_HEIGHT_FRACTION)) {
            StudAppFormSheetHeader(
                title = stringResource(R.string.blubber_channel_search),
                leading = FormSheetAction(stringResource(R.string.blubber_channel_editing_cancel), onClick = onDismiss),
                modifier = Modifier.padding(horizontal = Spacing.s),
            )
            StudAppSearchField(
                text = searchText,
                onTextChange = onSearchChange,
                placeholder = stringResource(R.string.blubber_channel_search_placeholder),
                clearContentDescription = stringResource(R.string.blubber_search_clear),
                modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.m),
            )
            when {
                results == null -> Text(
                    text = stringResource(R.string.blubber_channel_search_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.l),
                )
                results.isEmpty() -> StudAppEmptyState(
                    icon = Icons.Outlined.Search,
                    title = stringResource(R.string.blubber_channel_search_empty_title),
                    description = stringResource(R.string.blubber_channel_search_empty_desc),
                )
                else -> BlubberSearchHits(results, onSelect)
            }
        }
    }
}

@Composable
private fun BlubberSearchHits(results: List<BlubberComment>, onSelect: (BlubberComment) -> Unit) {
    val colors = studAppColors()
    val jumpLabel = stringResource(R.string.blubber_channel_search_jump)
    LazyColumn(Modifier.fillMaxWidth()) {
        items(results, key = { it.id }) { comment ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = jumpLabel, role = Role.Button) { onSelect(comment) }
                    .defaultMinSize(minHeight = HitTarget.minimum)
                    .padding(horizontal = Spacing.l, vertical = Spacing.s),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = comment.authorName.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(Spacing.s))
                    Text(
                        text = dateText(comment.mkdate),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    text = comment.bodyPlain,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackground,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(Modifier.padding(start = Spacing.l), color = colors.separator)
        }
    }
}

private const val SHEET_HEIGHT_FRACTION = 0.9f
