// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.data.sync.forum.ForumSyncResult
import de.studapp2.open.data.sync.forum.ForumSyncService
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** How the threads are ordered; pinned ones stay on top either way. */
enum class ForumSort { Activity, Created }

/** Why the list shows nothing. */
enum class ForumListEmpty { NoThreads, NoMatches, NothingUnread, OnlyHidden }

/**
 * A thread as the list shows it.
 *
 * @property postingsCount The server's count without the stored postings of hidden people.
 * @property unreadCount The server's unread count, never above [postingsCount].
 * @property courseTitle The thread's course, where the list spans several.
 */
data class ForumThreadItem(
    val thread: ForumDiscussion,
    val postingsCount: Int,
    val unreadCount: Int,
    val courseTitle: String? = null,
) {
    internal companion object {
        /** [thread] without the [hiddenPostings] stored of hidden people. */
        fun of(thread: ForumDiscussion, hiddenPostings: Int, courseTitle: String? = null): ForumThreadItem {
            val postings = (thread.postingsCount - hiddenPostings).coerceAtLeast(0)
            return ForumThreadItem(thread, postings, thread.unreadCount.coerceAtMost(postings), courseTitle)
        }
    }
}

/** Whether the title or the person who started the thread contains [needle]. */
internal fun ForumDiscussion.matches(needle: String): Boolean =
    title.contains(needle, ignoreCase = true) || authorName?.contains(needle, ignoreCase = true) == true

/** What stands below the search field. */
sealed interface ForumListContent {
    data object Loading : ForumListContent

    /**
     * The threads that pass search, filter and hidden people.
     *
     * @property empty Set when [threads] is empty.
     * @property isStale The last sync failed; this is what was stored before.
     */
    data class Threads(
        val threads: List<ForumThreadItem>,
        val empty: ForumListEmpty?,
        val isStale: Boolean = false,
    ) : ForumListContent

    /** The API does not serve this forum; it opens on the Stud.IP website. */
    data object WebFallback : ForumListContent

    data object Error : ForumListContent
}

/** What the thread list of a course shows. */
data class ForumListUiState(
    val content: ForumListContent = ForumListContent.Loading,
    val searchText: String = "",
    val sort: ForumSort = ForumSort.Activity,
    val onlyUnread: Boolean = false,
    val isRefreshing: Boolean = false,
)

/**
 * The threads of one course: the stored ones at once, then the server's.
 * Search, order and filter work on what is stored, without a request.
 */
class ForumListViewModel(
    private val syncService: ForumSyncService,
    private val stores: ForumStores,
    private val hiddenAuthors: HiddenAuthorRepository,
    private val orgId: String,
    private val courseId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(ForumListUiState())

    /** What the list shows. */
    val state = _state.asStateFlow()

    private var stored: List<ForumDiscussion> = emptyList()
    private var hiddenAuthorIds: Set<String> = emptySet()
    private var hiddenPostings: Map<String, Int> = emptyMap()
    private var lastResult: ForumSyncResult? = null
    private var loadJob: Job? = null
    private var loadAgain = false

    /**
     * Reads the forum again: on every visit (reading moved the unread counts)
     * and on pull. Asked for while a load runs, one more follows it.
     */
    fun load() {
        if (loadJob?.isActive == true) {
            loadAgain = true
            return
        }
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            readStore()
            show()
            do {
                loadAgain = false
                lastResult = syncService.syncDiscussions(courseId, orgId)
                readStore()
                show()
            } while (loadAgain)
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    fun onSearchChange(text: String) {
        _state.update { it.copy(searchText = text) }
        show()
    }

    fun onSortChange(sort: ForumSort) {
        _state.update { it.copy(sort = sort) }
        show()
    }

    fun onOnlyUnreadChange(onlyUnread: Boolean) {
        _state.update { it.copy(onlyUnread = onlyUnread) }
        show()
    }

    private suspend fun readStore() {
        hiddenAuthorIds = hiddenAuthors.all(orgId).mapTo(mutableSetOf()) { it.authorId }
        hiddenPostings = stores.postings.countsBy(hiddenAuthorIds, orgId)
        stored = stores.discussions.ofCourse(courseId, orgId)
    }

    private fun show() = _state.update { it.copy(content = contentFor(it)) }

    private fun contentFor(state: ForumListUiState): ForumListContent = when (lastResult) {
        ForumSyncResult.Denied, ForumSyncResult.Missing -> ForumListContent.WebFallback
        ForumSyncResult.Synced -> threads(state, isStale = false)
        ForumSyncResult.Failed -> if (stored.isEmpty()) ForumListContent.Error else threads(state, isStale = true)
        null -> if (stored.isEmpty()) ForumListContent.Loading else threads(state, isStale = false)
    }

    private fun threads(state: ForumListUiState, isStale: Boolean): ForumListContent.Threads {
        val visible = stored.filter { it.authorId == null || it.authorId !in hiddenAuthorIds }
        val needle = state.searchText.trim()
        val found = visible.filter { needle.isEmpty() || it.matches(needle) }
        val shown = found.sortedWith(order(state.sort)).map(::item).filter { !state.onlyUnread || it.unreadCount > 0 }
        val empty = when {
            shown.isNotEmpty() -> null
            stored.isEmpty() -> ForumListEmpty.NoThreads
            visible.isEmpty() -> ForumListEmpty.OnlyHidden
            found.isEmpty() -> ForumListEmpty.NoMatches
            else -> ForumListEmpty.NothingUnread
        }
        return ForumListContent.Threads(shown, empty, isStale)
    }

    private fun item(thread: ForumDiscussion): ForumThreadItem =
        ForumThreadItem.of(thread, hiddenPostings[thread.id] ?: 0)

    private fun order(sort: ForumSort): Comparator<ForumDiscussion> =
        compareByDescending<ForumDiscussion> { it.isSticky }
            .thenByDescending { if (sort == ForumSort.Activity) it.activityAt else it.mkdate }
}
