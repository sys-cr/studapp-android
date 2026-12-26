// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumQuote
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppHidePersonDialog
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.blubber.BlubberComposer
import de.studapp2.open.ui.components.blubber.KeepDraft
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.contentReporter
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.first

/** One thread, wired to its screen model. */
@Composable
internal fun ForumThreadScreen(
    viewModel: ForumThreadViewModel,
    onOpenWeb: (() -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    var pendingHideId by rememberSaveable { mutableStateOf<String?>(null) }
    val report = contentReporter(state.reportTo)
    val anonymous = stringResource(R.string.forum_anonymous)
    val unknown = stringResource(R.string.forum_unknown_author)

    LaunchedEffect(viewModel) { viewModel.load() }
    KeepDraft(viewModel.draft, onRestore = viewModel::onDraftChange)
    KeepQuote(viewModel, onQuote = { viewModel.startQuote(it, anonymous, unknown) })
    ForumThreadContentView(
        state = state,
        draft = draft,
        actions = ForumThreadActions(
            onRefresh = viewModel::load,
            onDraftChange = viewModel::onDraftChange,
            onSend = viewModel::send,
            onClearQuote = viewModel::clearQuote,
            onOpenWeb = onOpenWeb,
            onBack = onBack,
            postings = ForumPostingActions(
                onQuote = { viewModel.startQuote(it, anonymous, unknown) },
                onToggleReaction = viewModel::toggleReaction,
                onReport = { posting ->
                    report(
                        ContentReport.Item(
                            kind = ContentReport.Kind.FORUM_POSTING,
                            itemId = posting.id,
                            containerId = posting.discussionId,
                            createdAt = posting.mkdate,
                        ),
                    )
                },
                onHideAuthor = { pendingHideId = it.id },
            ),
        ),
        modifier = modifier,
    )
    state.posting(pendingHideId)?.let { posting ->
        StudAppHidePersonDialog(
            name = posting.authorName,
            onConfirm = {
                pendingHideId = null
                viewModel.hideAuthor(posting)
            },
            onDismiss = { pendingHideId = null },
        )
    }
    state.notice?.let { NoticeDialog(it, viewModel::acknowledgeNotice) }
}

/**
 * Quotes the posting again when the system ended the process in the background;
 * the screen model holds the quotation in every other case.
 */
@Composable
private fun KeepQuote(viewModel: ForumThreadViewModel, onQuote: (ForumPosting) -> Unit) {
    var savedId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(viewModel) {
        savedId?.let { id ->
            val loaded = viewModel.state.first { it.quote != null || it.content is ForumThreadContent.Postings }
            if (loaded.quote == null) loaded.posting(id)?.let(onQuote)
        }
        viewModel.state.collect { savedId = it.quote?.postingId }
    }
}

private fun ForumThreadUiState.posting(id: String?): ForumPosting? =
    (content as? ForumThreadContent.Postings)?.items?.firstOrNull { it.posting.id == id }?.posting

/** A thread: title, postings and, while it is open, the reply field. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForumThreadContentView(
    state: ForumThreadUiState,
    draft: String,
    actions: ForumThreadActions,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = actions.onBack)
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize().padding(bottom = bottomBarInset())) {
            ForumTopBar(title = stringResource(R.string.forum_title), onBack = actions.onBack)
            PullToRefreshBox(
                isRefreshing = state.isRefreshing && state.content != ForumThreadContent.Loading,
                onRefresh = actions.onRefresh,
                modifier = Modifier.weight(1f),
            ) {
                when (val content = state.content) {
                    ForumThreadContent.Loading -> LoadingView()
                    ForumThreadContent.WebFallback -> ThreadState { ForumWebFallback(actions.onOpenWeb) }
                    ForumThreadContent.Error -> ThreadState { ForumError(actions.onRefresh, actions.onOpenWeb) }
                    is ForumThreadContent.Postings -> Postings(state, content, actions.postings)
                }
            }
            if (state.canReply) ReplyArea(state, draft, actions)
            if (state.isClosed && state.content is ForumThreadContent.Postings) ClosedNotice()
        }
    }
}

/** A state that fills the space above the reply field and can still be pulled. */
@Composable
private fun ThreadState(content: @Composable () -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { Box(Modifier.fillParentMaxSize()) { content() } }
    }
}

@Composable
private fun Postings(state: ForumThreadUiState, content: ForumThreadContent.Postings, actions: ForumPostingActions) {
    val listState = rememberLazyListState()
    ShowOwnReply(content.items, onAdded = { listState.animateScrollToItem(listState.layoutInfo.totalItemsCount) })
    LazyColumn(
        Modifier.fillMaxSize().testTag("forum.postings"),
        state = listState,
        contentPadding = PaddingValues(horizontal = Spacing.l, vertical = Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        item(key = "title") { ThreadTitle(state) }
        if (content.isStale) item(key = "stale") { ForumStaleBanner() }
        if (content.empty != null) {
            item(key = "empty") { EmptyThread(content.empty) }
        }
        items(content.items, key = { it.posting.id }) { item ->
            ForumPostingCard(
                item = item,
                canReply = state.canReply,
                canReport = state.reportTo != null,
                actions = actions,
            )
        }
    }
}

/** Brings the person's own new posting on screen, but nobody else's. */
@Composable
private fun ShowOwnReply(items: List<ForumPostingItem>, onAdded: suspend () -> Unit) {
    val newest = items.lastOrNull()
    var known by remember { mutableStateOf(items.map { it.posting.id }.toSet()) }
    LaunchedEffect(newest?.posting?.id) {
        val isNew = known.isNotEmpty() && newest != null && newest.posting.id !in known
        known = items.map { it.posting.id }.toSet()
        if (isNew && newest?.isOwn == true) onAdded()
    }
}

@Composable
private fun ThreadTitle(state: ForumThreadUiState) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            state.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        if (state.isClosed) MarkerLabel(Icons.Outlined.Lock, stringResource(R.string.forum_closed))
    }
}

@Composable
private fun EmptyThread(empty: ForumThreadEmpty) {
    val (title, description) = when (empty) {
        ForumThreadEmpty.NoPostings -> R.string.forum_thread_empty_title to R.string.forum_thread_empty_desc
        ForumThreadEmpty.Closed -> R.string.forum_thread_empty_title to R.string.forum_thread_empty_closed_desc
        ForumThreadEmpty.OnlyHidden -> R.string.forum_only_hidden_title to R.string.forum_only_hidden_desc
    }
    StudAppEmptyState(
        icon = Icons.Outlined.Forum,
        title = stringResource(title),
        description = stringResource(description),
    )
}

@Composable
private fun ReplyArea(state: ForumThreadUiState, draft: String, actions: ForumThreadActions) {
    state.quote?.let { QuoteBanner(it, actions.onClearQuote) }
    BlubberComposer(
        text = draft,
        onTextChange = actions.onDraftChange,
        placeholder = stringResource(R.string.forum_composer_placeholder),
        sendLabel = stringResource(
            if (state.isSending) R.string.forum_composer_sending else R.string.forum_composer_send,
        ),
        onSend = actions.onSend,
        isSending = state.isSending,
    )
}

/** Stands where an open thread has its reply field. */
@Composable
private fun ClosedNotice() {
    val colors = studAppColors()
    Text(
        stringResource(R.string.forum_closed_note),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary)
            .padding(horizontal = Spacing.l, vertical = Spacing.m)
            .testTag("forum.closed"),
    )
}

/** The posting the next reply quotes. */
@Composable
private fun QuoteBanner(quote: ForumQuote, onClear: () -> Unit) {
    val colors = studAppColors()
    Row(
        Modifier.fillMaxWidth().background(colors.accentSoft).padding(start = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.FormatQuote,
            contentDescription = null,
            tint = colors.accentOnSoft,
            modifier = Modifier.size(20.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = Spacing.s, vertical = Spacing.s)) {
            Text(
                stringResource(R.string.forum_quote_replying, quote.author),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.accentOnSoft,
            )
            Text(
                quote.plainText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = QUOTE_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onClear) {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.forum_quote_clear),
                tint = colors.accentOnSoft,
            )
        }
    }
}

@Composable
private fun NoticeDialog(notice: ForumNotice, onDismiss: () -> Unit) {
    val (title, message) = when (notice) {
        ForumNotice.ReplyFailed -> R.string.forum_reply_failed_title to R.string.forum_reply_failed_message
        ForumNotice.ReplyUnconfirmed -> R.string.forum_reply_open_title to R.string.forum_reply_open_message
        ForumNotice.EarlierReplyArrived -> R.string.forum_reply_arrived_title to R.string.forum_reply_arrived_message
        ForumNotice.ReactionFailed -> R.string.forum_reaction_failed_title to R.string.forum_reaction_failed_message
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.forum_ok)) } },
    )
}

private const val QUOTE_LINES = 2
