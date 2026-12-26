// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.blubber.BlubberChannelSyncState
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberPollBackoff
import de.studapp2.open.core.domain.blubber.BlubberPollIntervals
import de.studapp2.open.core.domain.blubber.BlubberRange
import de.studapp2.open.core.domain.blubber.BlubberSyncTrigger
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.blubber.BlubberTimeline
import de.studapp2.open.core.domain.blubber.BlubberTimelineRow
import de.studapp2.open.core.domain.primaryHost
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.repository.readerId
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.sync.blubber.BlubberCommentEditor
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import de.studapp2.open.data.sync.blubber.BlubberOutboxWorker
import de.studapp2.open.data.sync.blubber.BlubberSyncOutcome
import de.studapp2.open.data.sync.blubber.BlubberSyncService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * What one open channel shows.
 *
 * @property rows Messages, gaps, the unread marker and what is still unsent.
 * @property isLoadingOlder Whether a request for older history is running.
 * @property historyExhausted Whether the beginning of the channel is reached.
 * @property isUnavailable Whether the server denies the channel.
 * @property hasLoadedOnce Whether the first sync has finished.
 * @property loadFailed Whether the server has not answered yet and the last attempt failed.
 * @property isFollowed Whether notifications for this channel are on.
 * @property editFailed Whether the last change was rejected; the message is unchanged.
 * @property sendFailed Whether the last message could not be queued; its text stays in the draft.
 * @property currentUserId Who is reading, so own messages can be told apart; empty while unknown.
 * @property mediaHost The institution's own host; pictures from anywhere else are not fetched.
 * @property reportTo Where reports go: the institution's validated
 *   support address, else the app's support (see [ContentReport.recipient]);
 *   null until the channel has opened.
 */
data class BlubberChannelUiState(
    val rows: List<BlubberTimelineRow> = emptyList(),
    val isLoadingOlder: Boolean = false,
    val historyExhausted: Boolean = false,
    val isUnavailable: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val loadFailed: Boolean = false,
    val isFollowed: Boolean = false,
    val editFailed: Boolean = false,
    val sendFailed: Boolean = false,
    val currentUserId: String = "",
    val mediaHost: String = "",
    val reportTo: ContentReport.Recipient? = null,
)

/**
 * One open channel: renders the stored window at once, syncs on open, polls
 * while visible, loads older history on demand and sends through the queue.
 *
 * The unread marker is frozen at the read position seen on open, so it does
 * not jump away while new messages arrive under the reader's eyes.
 */
class BlubberChannelViewModel(
    private val syncService: BlubberSyncService,
    private val outboxWorker: BlubberOutboxWorker,
    private val commentEditor: BlubberCommentEditor,
    private val conversationService: BlubberConversationService,
    private val stores: BlubberStores,
    private val organizationRepository: OrganizationRepository,
    private val userRepository: UserRepository,
    private val hiddenAuthors: HiddenAuthorRepository,
    private val orgId: String,
    private val threadId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(BlubberChannelUiState())

    /** What the channel shows. */
    val state = _state.asStateFlow()

    private val _thread = MutableStateFlow<BlubberThread?>(null)

    /** The channel itself, once it has been read from the store. */
    val thread = _thread.asStateFlow()

    private val _draft = MutableStateFlow("")

    /** The message being written. */
    val draft = _draft.asStateFlow()

    private val _editingComment = MutableStateFlow<BlubberComment?>(null)

    /** The own message being edited; the input carries its text. */
    val editingComment = _editingComment.asStateFlow()

    /** The new message alone, without the text of an edit. */
    val newMessage: Flow<String> = combine(_draft, _editingComment) { text, editing -> text.takeIf { editing == null } }
        .filterNotNull()

    // The new message that waits while another one is edited.
    private var draftBesideEdit = ""

    private val _searchResults = MutableStateFlow<List<BlubberComment>?>(null)

    /** Hits inside this channel; null when no search is running. */
    val searchResults = _searchResults.asStateFlow()

    private val _searchText = MutableStateFlow("")

    /** Current search term. */
    val searchText = _searchText.asStateFlow()

    private val _scrollTarget = MutableStateFlow<String?>(null)

    /** Row the view should bring on screen after a hit was chosen. */
    val scrollTarget = _scrollTarget.asStateFlow()

    private var dividerMarker: Long? = null
    private var openJob: Job? = null
    private var pollJob: Job? = null
    private var searchJob: Job? = null
    private var followJob: Job? = null
    private var consecutiveFailures = 0
    private var intervals = BlubberPollIntervals.defaults
    private var currentUserId = ""
    private var hiddenAuthorIds = emptySet<String>()
    private var isOpen = false
    private var isPaused = false
    private var hasSynced = false
    private var isQueueing = false

    /** Whether the user may write in this channel. */
    val canSend: Boolean get() = _thread.value?.isCommentable == true

    /**
     * Shows the stored window, syncs the newest one and starts polling. A
     * second call while the channel is open does nothing, so a screen that is
     * recreated (rotation) does not sync, poll or mark read twice.
     */
    fun open() {
        if (isOpen) return
        isOpen = true
        openJob = viewModelScope.launch {
            hiddenAuthorIds = hiddenAuthors.all(orgId).mapTo(mutableSetOf()) { it.authorId }
            val organization = organizationRepository.getOrganizationById(orgId)
            if (organization != null) intervals = BlubberPollIntervals.of(organization)
            resolveReader()
            val stored = stores.threads.find(threadId, orgId)
            _thread.value = stored
            dividerMarker = stored?.localVisitedAt
            _state.update {
                it.copy(
                    isFollowed = stored?.isFollowed == true,
                    mediaHost = organization?.primaryHost.orEmpty(),
                    reportTo = ContentReport.recipient(organization),
                )
            }
            refreshRows()
            sync(BlubberSyncTrigger.Open)
            _state.update { it.copy(hasLoadedOnce = true) }
            startPolling()
        }
    }

    /** Learns who is reading, unless it is known already. */
    private suspend fun resolveReader() {
        if (currentUserId.isNotEmpty()) return
        currentUserId = userRepository.readerId(orgId).orEmpty()
        _state.update { it.copy(currentUserId = currentUserId) }
    }

    /** The screen went to the background: nothing is polled until [resume]. */
    fun pause() {
        isPaused = true
        pollJob?.cancel()
        pollJob = null
    }

    /** The screen is visible again: polls, unless the opening still runs and does so itself. */
    fun resume() {
        isPaused = false
        if (isOpen && openJob?.isActive != true) startPolling()
    }

    /** Asks the server again after the first load failed. */
    fun retryLoad() {
        viewModelScope.launch { sync(BlubberSyncTrigger.Open) }
    }

    /**
     * Leaves the channel: stops opening and polling, marks it read even when the last
     * message never became visible, and trims the stored window.
     */
    fun close() {
        isOpen = false
        openJob?.cancel()
        openJob = null
        pollJob?.cancel()
        pollJob = null
        viewModelScope.launch {
            syncService.markVisited(threadId, orgId)
            syncService.closeChannel(threadId, orgId)
        }
    }

    /** The newest message is on screen: move the read marker. */
    fun reachedEnd() {
        viewModelScope.launch { syncService.markVisited(threadId, orgId) }
    }

    /** Loads the history before the oldest known message. */
    fun loadOlder() {
        if (_state.value.isLoadingOlder || _state.value.historyExhausted) return
        backfill(BlubberSyncTrigger.LoadOlder)
    }

    /** Loads the history a gap row stands for. */
    fun fillGap(range: BlubberRange) {
        if (_state.value.isLoadingOlder) return
        backfill(BlubberSyncTrigger.FillGap(range.to))
    }

    /** Called as the user types. */
    fun onDraftChange(text: String) {
        _draft.value = text
    }

    /**
     * Queues the draft, or applies the edit when one is in progress. The draft
     * is cleared only once the text is safe, queued or accepted as an edit,
     * so a failure leaves it in the composer for another try.
     */
    fun send() {
        val text = _draft.value.trim()
        // The draft stays in place while queueing, so a second tap must not
        // queue it twice.
        if (text.isEmpty() || !canSend || isQueueing) return
        isQueueing = true
        val editing = _editingComment.value
        viewModelScope.launch {
            try {
                if (editing != null) applyEdit(editing, text) else queue(text)
            } finally {
                isQueueing = false
            }
        }
    }

    private suspend fun applyEdit(editing: BlubberComment, text: String) {
        val applied = commentEditor.edit(editing, text)
        _state.update { it.copy(editFailed = !applied) }
        if (!applied) return
        _editingComment.value = null
        clearDraft(ifStill = text, next = draftBesideEdit)
        refreshRows()
    }

    private suspend fun queue(text: String) {
        val queued = suspendCatching {
            resolveReader()
            check(currentUserId.isNotEmpty()) { "The author is not known yet" }
            outboxWorker.enqueue(threadId, orgId, currentUserId, text)
        }
        if (queued.isFailure) {
            _state.update { it.copy(sendFailed = true) }
            return
        }
        clearDraft(ifStill = text)
        refreshRows()
        outboxWorker.drain(orgId)
        refreshRows()
    }

    /** Keeps whatever the user typed while the send was in flight. */
    private fun clearDraft(ifStill: String, next: String = "") {
        if (_draft.value.trim() == ifStill) _draft.value = next
    }

    /** The user has seen that queueing failed. */
    fun acknowledgeSendFailure() {
        _state.update { it.copy(sendFailed = false) }
    }

    /** Turns notifications for this channel on or off. */
    fun toggleFollow() {
        if (followJob?.isActive == true) return
        val wanted = !_state.value.isFollowed
        _state.update { it.copy(isFollowed = wanted) }
        followJob = viewModelScope.launch {
            val stored = suspendCatching { conversationService.setFollowed(wanted, threadId, orgId) }
            if (stored.isFailure) _state.update { it.copy(isFollowed = !wanted, editFailed = true) }
        }
    }

    /** Searches this channel on the server; the hits are a view, not a sync. */
    fun search(term: String) {
        _searchText.value = term
        searchJob?.cancel()
        val query = term.trim()
        if (query.length < MIN_SEARCH_LENGTH) {
            _searchResults.value = null
            return
        }
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            _searchResults.value = syncService.searchComments(threadId, orgId, query)
                .filter { it.authorId !in hiddenAuthorIds }
        }
    }

    /** Drops the search. */
    fun clearSearch() {
        searchJob?.cancel()
        _searchText.value = ""
        _searchResults.value = null
    }

    /**
     * Brings a message on screen, loading the window around it when the stored
     * history does not reach that far back yet.
     */
    fun jumpTo(comment: BlubberComment) {
        clearSearch()
        viewModelScope.launch {
            val key = BlubberTimelineRow.commentKey(comment.id)
            if (_state.value.rows.none { it.key == key }) {
                sync(BlubberSyncTrigger.FillGap(comment.mkdate + 1))
            }
            _scrollTarget.value = key
        }
    }

    /** The view has scrolled to the target. */
    fun consumeScrollTarget() {
        _scrollTarget.value = null
    }

    /** Starts editing one of the user's own messages. */
    fun beginEdit(comment: BlubberComment) {
        if (_editingComment.value == null) draftBesideEdit = _draft.value
        _editingComment.value = comment
        _draft.value = comment.contentRaw
    }

    /** Stops editing without changing anything; what was typed before comes back. */
    fun cancelEdit() {
        _editingComment.value = null
        _draft.value = draftBesideEdit
    }

    /** Deletes one of the user's own messages. */
    fun delete(comment: BlubberComment) {
        viewModelScope.launch {
            val removed = commentEditor.delete(comment)
            _state.update { it.copy(editFailed = !removed) }
            if (removed && _editingComment.value?.id == comment.id) cancelEdit()
            refreshRows()
        }
    }

    /** Queues a rejected message again. */
    fun retry(item: BlubberOutboxItem) {
        viewModelScope.launch {
            outboxWorker.retry(item.id, orgId)
            outboxWorker.drain(orgId)
            refreshRows()
        }
    }

    /** Drops a rejected message. */
    fun discard(item: BlubberOutboxItem) {
        viewModelScope.launch {
            outboxWorker.discard(item.id, orgId)
            refreshRows()
        }
    }

    /**
     * Hides everything [comment]'s author writes, on this device only. The
     * author is not told and Stud.IP keeps the content; the settings list the
     * person so the user can undo it.
     */
    fun hideAuthor(comment: BlubberComment) {
        val authorId = comment.authorId ?: return
        if (currentUserId.isEmpty() || authorId == currentUserId) return
        viewModelScope.launch {
            hiddenAuthors.hide(
                HiddenAuthor(
                    orgId = orgId,
                    authorId = authorId,
                    name = comment.authorName.orEmpty(),
                    hiddenAt = System.currentTimeMillis() / MILLIS_PER_SECOND,
                ),
            )
            hiddenAuthorIds = hiddenAuthorIds + authorId
            refreshRows()
        }
    }

    /** The failure notice has been shown. */
    fun acknowledgeEditFailure() {
        _state.update { it.copy(editFailed = false) }
    }

    private fun backfill(trigger: BlubberSyncTrigger) {
        viewModelScope.launch {
            _state.update { it.copy(isLoadingOlder = true) }
            try {
                sync(trigger)
            } finally {
                _state.update { it.copy(isLoadingOlder = false) }
            }
        }
    }

    private suspend fun sync(trigger: BlubberSyncTrigger) {
        when (syncService.syncChannel(threadId, orgId, trigger)) {
            is BlubberSyncOutcome.Synced -> {
                consecutiveFailures = 0
                hasSynced = true
                resolveReader()
                _state.update { it.copy(loadFailed = false, isUnavailable = false) }
                if (_thread.value == null) learnThread()
            }
            is BlubberSyncOutcome.Failed -> {
                consecutiveFailures++
                if (!hasSynced) _state.update { it.copy(loadFailed = true) }
            }
            BlubberSyncOutcome.Unavailable -> {
                _state.update { it.copy(isUnavailable = true) }
                pollJob?.cancel()
            }
        }
        refreshRows()
    }

    /** Reads the channel from the server's list; it is not stored yet when a link opened it before the list was. */
    private suspend fun learnThread() {
        if (syncService.syncList(orgId, full = true) !is BlubberSyncOutcome.Synced) return
        val stored = stores.threads.find(threadId, orgId) ?: return
        _thread.value = stored
        _state.update { it.copy(isFollowed = stored.isFollowed) }
    }

    private suspend fun refreshRows() {
        val comments = stores.comments.all(threadId, orgId).filter { it.authorId !in hiddenAuthorIds }
        val syncState = stores.threads.syncState(threadId, orgId) ?: BlubberChannelSyncState()
        val queued = stores.outbox.allInThread(threadId, orgId)
        val rows = BlubberTimeline.rows(comments, syncState.ranges, queued, dividerMarker, currentUserId)
        _state.update { it.copy(rows = rows, historyExhausted = syncState.historyExhausted) }
    }

    private fun startPolling() {
        // A channel the server denies stays denied; polling it again every
        // few seconds only costs battery and requests.
        if (isPaused || _state.value.isUnavailable) return
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive && !_state.value.isUnavailable) {
                val seconds = BlubberPollBackoff.delaySeconds(
                    baseSeconds = intervals.channelOpenSeconds,
                    consecutiveFailures = consecutiveFailures,
                    jitter = Math.random(),
                    maxSeconds = intervals.maxBackoffSeconds,
                )
                delay((seconds * MILLIS_PER_SECOND).toLong())
                outboxWorker.drain(orgId)
                sync(BlubberSyncTrigger.Poll)
            }
        }
    }

    private companion object {
        const val MIN_SEARCH_LENGTH = 3
        const val SEARCH_DEBOUNCE_MILLIS = 300L
        const val MILLIS_PER_SECOND = 1_000
    }
}
