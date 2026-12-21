// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * The forum of one course: the thread list with a thread on top of it. Coming
 * back to the list reads it again, since reading a thread moved its counts.
 *
 * @param onOpenWeb Opens the course's forum on the Stud.IP website; null when
 *   the site has no usable web address.
 */
@Composable
fun ForumRoot(
    viewModels: ForumViewModels,
    onOpenWeb: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var openDiscussionId by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val discussionId = openDiscussionId
    if (discussionId != null) {
        ForumThreadScreen(
            viewModel = viewModels.thread(discussionId),
            onOpenWeb = onOpenWeb,
            onBack = { openDiscussionId = null },
            modifier = modifier,
        )
        return
    }
    val viewModel = viewModels.list()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.load() }
    ForumListContentView(
        state = state,
        actions = ForumListActions(
            onOpen = { openDiscussionId = it.id },
            onSearchChange = viewModel::onSearchChange,
            onSortChange = viewModel::onSortChange,
            onOnlyUnreadChange = viewModel::onOnlyUnreadChange,
            onRefresh = viewModel::load,
            onOpenWeb = onOpenWeb,
            onBack = onClose,
        ),
        listState = listState,
        modifier = modifier,
    )
}
