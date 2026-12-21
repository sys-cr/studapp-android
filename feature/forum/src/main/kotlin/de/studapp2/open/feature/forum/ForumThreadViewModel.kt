// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumMarkup
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumQuote
import de.studapp2.open.core.domain.forum.ForumReactionTally
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.sync.forum.ForumReplyResult
import de.studapp2.open.data.sync.forum.ForumSyncResult
import de.studapp2.open.data.sync.forum.ForumSyncService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why a thread shows no postings. */
enum class ForumThreadEmpty { NoPostings, Closed, OnlyHidden }

/** What the person has to be told once about something they did. */
enum class ForumNotice { ReplyFailed, ReplyUnconfirmed, EarlierReplyArrived, ReactionFailed }

/**
 * A posting as the thread shows it.
 *
 * @property isOwn Written by the reader, also anonymously.
 * @property canHide Whether its author can be hidden: a known other person.
 */
data class ForumPostingItem(
    val posting: ForumPosting,
    val tallies: List<ForumReactionTally>,
    val isOwn: Boolean = false,
    val canHide: Boolean = false,
)

/** What stands below the thread's title. */
sealed interface ForumThreadContent {
    data object Loading : ForumThreadContent

    /**
     * @property empty Set when [items] is empty.
     * @property isStale The last sync failed; this is what was stored before.
     */
    data class Postings(
        val items: List<ForumPostingItem>,
        val empty: ForumThreadEmpty?,
        val isStale: Boolean = false,
    ) : ForumThreadContent

    /** The API does not serve this thread; the forum opens on the Stud.IP website. */
    data object WebFallback : ForumThreadContent

    data object Error : ForumThreadContent
}

/**
 * What one thread shows.
 *
 * @property reportAddress Where reports go (see [ContentReport.recipient]);
 *   null until it is known, and reporting is not offered before.
 */
data class ForumThreadUiState(
    val title: String = "",
    val isClosed: Boolean = false,
    val canReply: Boolean = false,
    val content: ForumThreadContent = ForumThreadContent.Loading,
    val isRefreshing: Boolean = false,
    val quote: ForumQuote? = null,
    val isSending: Boolean = false,
    val notice: ForumNotice? = null,
    val reportAddress: String? = null,
)

/** The forum's stores, taken as one dependency. */
data class ForumStores(val discussions: ForumDiscussionRepository, val postings: ForumPostingRepository)

/**
 * One thread: the stored postings at once, then the server's, with a reply
 * field, quotations and reactions.
 *
 * What is typed stays until the reply has arrived, over an error as well as
 * over leaving the thread and coming back.
 */
class ForumThreadViewModel(
    private val syncService: ForumSyncService,
    private val stores: ForumStores,
    private val hiddenAuthors: HiddenAuthorRepository,
    private val organizations: OrganizationRepository,
    private val users: UserRepository,
    private val orgId: String,
    private val courseId: String,
    private val discussionId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(ForumThreadUiState())

    /** What the thread shows. */
    val state = _state.asStateFlow()

    private val _draft = MutableStateFlow("")

    /** The reply being written. */
    val draft = _draft.asStateFlow()

    private var discussion: ForumDiscussion? = null
    private var stored: List<ForumPosting> = emptyList()
    private var hiddenAuthorIds: Set<String> = emptySet()
    private var currentUserId: String? = null
    private var lastResult: ForumSyncResult? = null
    private var loadJob: Job? = null
    private var isReacting = false

    /** Reads the thread again; the server marks it read. */
    fun load() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            if (_state.value.reportAddress == null) {
                val support = organizations.getOrganizationById(orgId)?.supportEmail
                _state.update { it.copy(reportAddress = ContentReport.recipient(support)) }
            }
            if (currentUserId == null) currentUserId = users.storedProfile(orgId)?.id
            readStore()
            show()
            refresh()
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    private suspend fun refresh() {
        // Opened again after the process was gone, the thread itself may be missing.
        if (discussion == null) syncService.syncDiscussions(courseId, orgId)
        lastResult = syncService.syncPostings(discussionId, courseId, orgId)
        if (currentUserId == null) currentUserId = syncService.currentUserId()
        readStore()
        show()
    }

    /** Called as the person types. */
    fun onDraftChange(text: String) {
        _draft.value = text
    }

    /**
     * Quotes [posting] in the next reply. An anonymous one is quoted as
     * [anonymous], also the person's own, whose name the server would tell.
     * Quotations inside the posting are left out.
     */
    fun startQuote(posting: ForumPosting, anonymous: String, unknown: String) {
        val quote = ForumQuote(
            postingId = posting.id,
            author = posting.shownAuthor(anonymous, unknown),
            plainText = ForumMarkup.ownText(posting.bodyHtml),
        )
        _state.update { it.copy(quote = quote) }
    }

    /** Drops the quotation; the typed text stays. */
    fun clearQuote() = _state.update { it.copy(quote = null) }

    /** Sends the draft. */
    fun send() {
        val text = _draft.value
        val before = _state.value
        if (text.isBlank() || !before.canReply || before.isSending) return
        _state.update { it.copy(isSending = true) }
        viewModelScope.launch {
            val result = syncService.reply(text, before.quote, discussionId, courseId, orgId)
            if (result == ForumReplyResult.Sent) {
                // Whatever was typed while it was on its way is the next reply.
                _draft.update { it.removePrefix(text).trimStart() }
                _state.update { it.copy(quote = it.quote.takeIf { quote -> quote != before.quote }) }
                readStore()
            }
            _state.update { it.copy(isSending = false, notice = noticeFor(result) ?: it.notice) }
            show()
            if (result == ForumReplyResult.Sent) refresh()
        }
    }

    private fun noticeFor(result: ForumReplyResult): ForumNotice? = when (result) {
        ForumReplyResult.Sent -> null
        ForumReplyResult.Failed -> ForumNotice.ReplyFailed
        ForumReplyResult.Unconfirmed -> ForumNotice.ReplyUnconfirmed
        ForumReplyResult.EarlierArrived -> ForumNotice.EarlierReplyArrived
    }

    /** Places [emoji] on [posting] or takes the person's own one back. */
    fun toggleReaction(posting: ForumPosting, emoji: String) {
        if (isReacting) return
        isReacting = true
        viewModelScope.launch {
            val done = syncService.toggleReaction(posting, emoji)
            readStore()
            if (!done) _state.update { it.copy(notice = ForumNotice.ReactionFailed) }
            show()
            isReacting = false
            if (done) refresh()
        }
    }

    /**
     * Hides everything the author of [posting] writes, on this device only.
     * Never for an anonymous posting: the list of hidden people shows names.
     */
    fun hideAuthor(posting: ForumPosting) {
        if (!canHide(posting)) return
        val authorId = posting.authorId ?: return
        viewModelScope.launch {
            hiddenAuthors.hide(
                HiddenAuthor(
                    orgId = orgId,
                    authorId = authorId,
                    name = posting.authorName.orEmpty(),
                    hiddenAt = System.currentTimeMillis() / MILLIS_PER_SECOND,
                ),
            )
            _state.update { it.copy(quote = it.quote?.takeIf { quote -> quote.postingId != posting.id }) }
            readStore()
            show()
        }
    }

    /** The notice has been read. */
    fun acknowledgeNotice() = _state.update { it.copy(notice = null) }

    private suspend fun readStore() {
        hiddenAuthorIds = hiddenAuthors.all(orgId).mapTo(mutableSetOf()) { it.authorId }
        // The last known thread keeps the title when its row is gone.
        discussion = stores.discussions.find(discussionId, orgId) ?: discussion
        stored = stores.postings.ofDiscussion(discussionId, orgId)
    }

    private fun show() = _state.update {
        val content = content()
        val isClosed = discussion?.isClosed == true
        it.copy(
            title = discussion?.title.orEmpty(),
            isClosed = isClosed,
            canReply = discussion != null && !isClosed && content is ForumThreadContent.Postings,
            content = content,
        )
    }

    private fun content(): ForumThreadContent = when (lastResult) {
        ForumSyncResult.Denied, ForumSyncResult.Missing -> ForumThreadContent.WebFallback
        ForumSyncResult.Synced -> postings(isStale = false)
        ForumSyncResult.Failed -> if (stored.isEmpty()) ForumThreadContent.Error else postings(isStale = true)
        null -> if (stored.isEmpty()) ForumThreadContent.Loading else postings(isStale = false)
    }

    private fun postings(isStale: Boolean): ForumThreadContent.Postings {
        val items = stored.filter { it.authorId == null || it.authorId !in hiddenAuthorIds }.map { posting ->
            ForumPostingItem(
                posting = posting,
                tallies = posting.reactionTallies(currentUserId, hiddenAuthorIds),
                isOwn = isOwn(posting),
                canHide = canHide(posting),
            )
        }
        val empty = when {
            items.isNotEmpty() -> null
            stored.isNotEmpty() -> ForumThreadEmpty.OnlyHidden
            discussion?.isClosed == true -> ForumThreadEmpty.Closed
            else -> ForumThreadEmpty.NoPostings
        }
        return ForumThreadContent.Postings(items, empty, isStale)
    }

    private fun isOwn(posting: ForumPosting) = currentUserId != null && posting.authorId == currentUserId

    /** Only once it is known who is reading, so nobody hides themselves. */
    private fun canHide(posting: ForumPosting) =
        currentUserId != null && posting.authorId != null && !posting.isAnonymous && !isOwn(posting)

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}
