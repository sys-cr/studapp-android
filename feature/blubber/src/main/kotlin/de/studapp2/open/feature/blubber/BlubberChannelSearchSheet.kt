// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import de.studapp2.open.core.domain.blubber.BlubberComment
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
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
            Text(
                text = stringResource(R.string.blubber_channel_search),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            StudAppSearchField(
                text = searchText,
                onTextChange = onSearchChange,
                placeholder = stringResource(R.string.blubber_channel_search_placeholder),
                clearContentDescription = stringResource(R.string.blubber_search_clear),
                modifier = Modifier.padding(vertical = Spacing.s),
            )
            when {
                results == null -> Text(
                    text = stringResource(R.string.blubber_channel_search_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                results.isEmpty() -> Column {
                    Text(
                        text = stringResource(R.string.blubber_channel_search_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = stringResource(R.string.blubber_channel_search_empty_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                else -> BlubberSearchHits(results, onSelect)
            }
        }
    }
}

@Composable
private fun BlubberSearchHits(results: List<BlubberComment>, onSelect: (BlubberComment) -> Unit) {
    val colors = studAppColors()
    val openLabel = stringResource(R.string.blubber_a11y_open_channel)
    LazyColumn(Modifier.fillMaxWidth()) {
        items(results, key = { it.id }) { comment ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = openLabel, role = Role.Button) { onSelect(comment) }
                    .defaultMinSize(minHeight = HitTarget.minimum)
                    .padding(vertical = Spacing.s),
            ) {
                Text(
                    text = comment.bodyPlain,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(comment.authorName, dateTimeText(comment.mkdate)).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}
