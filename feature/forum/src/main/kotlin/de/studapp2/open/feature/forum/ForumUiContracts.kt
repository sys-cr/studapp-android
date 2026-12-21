// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.compose.runtime.Composable
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting

/** Builds the forum's screen models; supplied where the app's dependencies live. */
interface ForumViewModels {
    @Composable
    fun list(): ForumListViewModel

    @Composable
    fun thread(discussionId: String): ForumThreadViewModel
}

/** What the thread list can do. */
data class ForumListActions(
    val onOpen: (ForumDiscussion) -> Unit = {},
    val onSearchChange: (String) -> Unit = {},
    val onSortChange: (ForumSort) -> Unit = {},
    val onOnlyUnreadChange: (Boolean) -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onOpenWeb: (() -> Unit)? = null,
    val onBack: () -> Unit = {},
)

/** What a thread can do. */
data class ForumThreadActions(
    val onRefresh: () -> Unit = {},
    val onDraftChange: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onClearQuote: () -> Unit = {},
    val onOpenWeb: (() -> Unit)? = null,
    val onBack: () -> Unit = {},
    val postings: ForumPostingActions = ForumPostingActions(),
)

/** What a posting can do. */
data class ForumPostingActions(
    val onQuote: (ForumPosting) -> Unit = {},
    val onToggleReaction: (ForumPosting, String) -> Unit = { _, _ -> },
    val onReport: (ForumPosting) -> Unit = {},
    val onHideAuthor: (ForumPosting) -> Unit = {},
)
