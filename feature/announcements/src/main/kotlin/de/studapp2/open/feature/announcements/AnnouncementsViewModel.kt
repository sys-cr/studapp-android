// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.ListWindow
import de.studapp2.open.core.util.launchWrite
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AnnouncementsUiState {
    data object Loading : AnnouncementsUiState
    data class Loaded(val items: List<Announcement>) : AnnouncementsUiState

    /** Load failure. Carries no detail: an exception message is not a user-facing text. */
    data object Error : AnnouncementsUiState
}

/**
 * The announcement feed, read from the store.
 *
 * @param hasSynced Whether the announcements were ever fetched completely. A
 *   sync reports no failure, and before the first one an empty store says nothing.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AnnouncementsViewModel(
    private val repository: AnnouncementRepository,
    private val courseRepository: CourseRepository,
    private val orgId: String,
    private val hasSynced: suspend () -> Boolean,
) : ViewModel() {

    /** What an empty store means. */
    private enum class FirstLoad { Running, Failed, Done }

    private val firstLoad = MutableStateFlow(FirstLoad.Running)

    /** Bumped to read the store again after it failed. */
    private val retries = MutableStateFlow(0)

    val uiState: StateFlow<AnnouncementsUiState> = retries
        .flatMapLatest {
            combine(repository.getAnnouncements(orgId, ListWindow.PAGE), firstLoad, ::stateOf)
                .catch { emit(AnnouncementsUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnnouncementsUiState.Loading)

    private fun stateOf(items: List<Announcement>, load: FirstLoad): AnnouncementsUiState = when {
        items.isNotEmpty() || load == FirstLoad.Done -> AnnouncementsUiState.Loaded(items)
        load == FirstLoad.Failed -> AnnouncementsUiState.Error
        else -> AnnouncementsUiState.Loading
    }

    /** courseId → course title, for the "Hochschulweit"/per-course cluster headers. */
    val courseTitles: StateFlow<Map<String, String>> = courseRepository.getAllCourses(orgId)
        .map { courses -> courses.associate { it.id to it.displayTitle } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Single announcement by id (for the detail screen), reactive to read-state changes. */
    fun announcement(id: String) = repository.getAnnouncement(id, orgId)

    private val _refreshing = MutableStateFlow(false)

    /** True while a pull-to-refresh sync runs; the list shows the indicator until it ends. */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    init {
        viewModelScope.launch {
            if (!wasSynced()) suspendCatching { repository.syncAnnouncements(orgId) }
            finishFirstLoad()
        }
    }

    private suspend fun wasSynced(): Boolean = suspendCatching { hasSynced() }.getOrDefault(false)

    private suspend fun finishFirstLoad() {
        firstLoad.value = if (wasSynced()) FirstLoad.Done else FirstLoad.Failed
    }

    fun refresh() {
        if (uiState.value is AnnouncementsUiState.Error) retries.update { it + 1 }
        viewModelScope.launch {
            _refreshing.value = true
            try {
                suspendCatching { repository.syncAnnouncements(orgId) }
                finishFirstLoad()
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun markRead(id: String) {
        viewModelScope.launchWrite { repository.markRead(id) }
    }

    /** Marks the announcements [ids] read in one write (the selection's "Auswahl als gelesen markieren"). */
    fun markRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launchWrite { repository.markRead(ids, orgId) }
    }

    /**
     * "Alle als gelesen markieren": marks the unread announcements the list
     * currently shows – the loaded page narrowed by the search [query] – as
     * read. Announcements the filter hides keep their state, as on iOS.
     */
    fun markAllReadInFilter(query: String) {
        val items = (uiState.value as? AnnouncementsUiState.Loaded)?.items ?: return
        val ids = unreadInFilter(items, query.trim(), courseTitles.value).map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launchWrite { repository.markRead(ids, orgId) }
    }
}
