// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.blubber.BlubberCapability
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberPollBackoff
import de.studapp2.open.core.domain.blubber.BlubberPollIntervals
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.repository.readerId
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.sync.blubber.BlubberSyncOutcome
import de.studapp2.open.data.sync.blubber.BlubberSyncService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One conversation as the list shows it. */
data class BlubberChannelItem(
    val thread: BlubberThread,
    val unreadCount: Int,
    val previewText: String?,
    /** Stud.IP colour group of the channel's course, if it belongs to one. */
    val colorGroup: Int?,
)

/** Channels of one kind, in the order the list shows them. */
data class BlubberListSection(
    val contextType: BlubberContextType,
    val items: List<BlubberChannelItem>,
)

/** What the conversation list shows. */
sealed interface BlubberListUiState {
    /** The cache is being read and the first sync is running. */
    data object Loading : BlubberListUiState

    /**
     * Channels grouped by kind.
     *
     * @property sections Groups in their fixed order.
     */
    data class Loaded(val sections: List<BlubberListSection>) : BlubberListUiState

    /** Nothing could be read and nothing is cached. */
    data object Error : BlubberListUiState

    /** The institution does not offer the chat at all. */
    data object Unsupported : BlubberListUiState
}

/**
 * The conversation list: shows the cache at once, syncs on open and keeps
 * itself current while it is the visible surface.
 *
 * Polling only runs while the list is on screen. When a channel opens, the
 * list stops and picks up again on the way back – otherwise both surfaces
 * would poll the same institution at the same time for something only one of
 * them can show.
 */
class BlubberListViewModel(
    private val syncService: BlubberSyncService,
    private val stores: BlubberStores,
    private val courseRepository: CourseRepository,
    private val organizationRepository: OrganizationRepository,
    private val userRepository: UserRepository,
    private val hiddenAuthors: HiddenAuthorRepository,
    private val orgId: String,
) : ViewModel() {
    private val _state = MutableStateFlow<BlubberListUiState>(BlubberListUiState.Loading)

    /** What the list shows. */
    val state = _state.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)

    /** Whether a pull-to-refresh is running; the first load has its own indicator. */
    val isRefreshing = _isRefreshing.asStateFlow()

    private val _searchResults = MutableStateFlow<List<BlubberChannelItem>?>(null)

    /** Server hits while searching; null when no search is running. */
    val searchResults = _searchResults.asStateFlow()

    private val _searchText = MutableStateFlow("")

    /** Current search term. */
    val searchText = _searchText.asStateFlow()

    /** Loading, syncing and polling for the visible list; [stop] ends all of it. */
    private var activeJob: Job? = null
    private var searchJob: Job? = null
    private var consecutiveFailures = 0
    private var intervals = BlubberPollIntervals.defaults
    private var currentUserId = ""

    /** Whether the opening sequence still has to run, because it was never finished. */
    private var openingDue = true

    /** Whether the server has answered once; before that an empty store says nothing. */
    private var hasSynced = false

    /** Opens the list: reads the cache, runs a full sync and starts polling. */
    fun start() {
        openingDue = true
        activeJob?.cancel()
        activeJob = viewModelScope.launch {
            val organization = organizationRepository.getOrganizationById(orgId)
            if (organization != null && !BlubberCapability.isEnabled(organization)) {
                _state.value = BlubberListUiState.Unsupported
                return@launch
            }
            if (organization != null) intervals = BlubberPollIntervals.of(organization)
            currentUserId = userRepository.readerId(orgId).orEmpty()
            load()
            if (sync(full = true)) openingDue = false
            poll()
        }
    }

    /**
     * The list is visible again, after a channel closed or the app came back:
     * re-reads the cache and polls. An opening that [stop] interrupted starts
     * over; one that is still running is left alone.
     */
    fun resume() {
        if (activeJob?.isActive == true) return
        if (openingDue) {
            start()
            return
        }
        activeJob = viewModelScope.launch {
            load()
            poll()
        }
    }

    /** Stops everything that runs for the visible list; the cache stays. */
    fun stop() {
        activeJob?.cancel()
        activeJob = null
    }

    /** Pull-to-refresh: a full sync including channels that disappeared. */
    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                sync(full = true)
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    /** Searches channels on the server; the hits are a view, not a sync. */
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
            // The search pages through the server; a channel that moves between two
            // pages comes back twice, and a repeated id is a duplicate LazyColumn key
            // that crashes the list.
            val hits = syncService.searchThreads(orgId, query).distinctBy { it.id }
            _searchResults.value = hits.map { item(it, unreadCount = 0, previewText = null) }
        }
    }

    /** Drops the search and shows the stored channels again. */
    fun clearSearch() {
        searchJob?.cancel()
        _searchText.value = ""
        _searchResults.value = null
    }

    /** Syncs and shows the result; false when the server could not be asked. */
    private suspend fun sync(full: Boolean): Boolean {
        val outcome = syncService.syncList(orgId, full)
        if (outcome is BlubberSyncOutcome.Failed) {
            consecutiveFailures++
            if (_state.value !is BlubberListUiState.Loaded) _state.value = BlubberListUiState.Error
            return false
        }
        consecutiveFailures = 0
        hasSynced = true
        load()
        return true
    }

    private suspend fun load() {
        val threads = suspendCatching { stores.threads.all(orgId) }.getOrNull()
        if (threads == null) {
            _state.value = BlubberListUiState.Error
            return
        }
        // Nothing stored and nothing heard from the server is not "no chats".
        if (threads.isEmpty() && !hasSynced) return
        // People the user hid on this device count neither as unread nor as preview.
        val hidden = suspendCatching { hiddenAuthors.all(orgId) }.getOrDefault(emptyList())
            .mapTo(mutableSetOf()) { it.authorId }
        val items = threads.map { thread ->
            item(
                thread = thread,
                unreadCount = syncService.unreadCount(thread.id, orgId, currentUserId, hidden),
                previewText = syncService.newestVisibleComment(thread.id, orgId, hidden)?.bodyPlain,
            )
        }
        _state.value = BlubberListUiState.Loaded(sections(items))
    }

    private suspend fun item(
        thread: BlubberThread,
        unreadCount: Int,
        previewText: String?,
    ): BlubberChannelItem = BlubberChannelItem(
        thread = thread,
        unreadCount = unreadCount,
        previewText = previewText,
        colorGroup = courseColorGroup(thread),
    )

    /** A course channel keeps the colour the user gave that course. */
    private suspend fun courseColorGroup(thread: BlubberThread): Int? {
        if (thread.contextType != BlubberContextType.COURSE) return null
        val courseId = thread.contextId ?: return null
        return courseRepository.getCourseById(courseId, orgId)?.colorGroup
    }

    private fun sections(items: List<BlubberChannelItem>): List<BlubberListSection> {
        val order = BlubberContextType.listOrder
        return order.mapNotNull { type ->
            val matching = ordered(items.filter { it.thread.contextType == type })
            if (matching.isEmpty()) null else BlubberListSection(type, matching)
        }
    }

    /** The institution-wide stream leads its section; the rest is newest first. */
    private fun ordered(items: List<BlubberChannelItem>): List<BlubberChannelItem> = items.sortedWith(
        compareBy<BlubberChannelItem> { it.thread.id != BlubberThread.GLOBAL_STREAM_ID }
            .thenByDescending { it.thread.latestActivity ?: 0L },
    )

    private suspend fun poll() {
        while (true) {
            val seconds = BlubberPollBackoff.delaySeconds(
                baseSeconds = intervals.listSeconds,
                consecutiveFailures = consecutiveFailures,
                jitter = Math.random(),
                maxSeconds = intervals.maxBackoffSeconds,
            )
            delay((seconds * MILLIS_PER_SECOND).toLong())
            sync(full = false)
        }
    }

    private companion object {
        const val MIN_SEARCH_LENGTH = 3
        const val SEARCH_DEBOUNCE_MILLIS = 300L
        const val MILLIS_PER_SECOND = 1_000
    }
}
