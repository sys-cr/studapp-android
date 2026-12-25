// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.SemesterSelector
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.data.sync.forum.ForumSyncResult
import de.studapp2.open.data.sync.forum.ForumSyncService
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Which threads the overview shows. */
enum class ForumScope {
    All,

    /** Threads the person wrote in. */
    Mine,

    /** Threads the person subscribed to in Stud.IP, directly or with their topic. */
    Subscribed,
}

/** Why the overview shows nothing. */
enum class ForumOverviewEmpty { NoThreads, NothingMine, NothingSubscribed, NoMatches, NothingUnread, OnlyHidden }

/** What stands below the overview's search field. */
sealed interface ForumOverviewContent {
    data object Loading : ForumOverviewContent

    /**
     * The threads that pass scope, search, filter and hidden people.
     *
     * @property empty Set when [threads] is empty.
     * @property isStale Some course did not answer; its threads are what was stored before.
     * @property webOnlyCourses How many courses do not serve their forum to the app.
     */
    data class Threads(
        val threads: List<ForumThreadItem>,
        val empty: ForumOverviewEmpty?,
        val isStale: Boolean = false,
        val webOnlyCourses: Int = 0,
    ) : ForumOverviewContent

    /** No course serves its forum to the app. */
    data object WebOnly : ForumOverviewContent

    data object Error : ForumOverviewContent
}

/** What the overview of all forums shows. */
data class ForumOverviewUiState(
    val content: ForumOverviewContent = ForumOverviewContent.Loading,
    val searchText: String = "",
    val scope: ForumScope = ForumScope.All,
    val onlyUnread: Boolean = false,
    val isRefreshing: Boolean = false,
)

/** The courses whose forums the overview spans. */
class ForumCourses(private val courses: CourseRepository, private val semesters: SemesterRepository) {
    /** The courses of the current semester and every study group. */
    suspend fun current(orgId: String, nowSeconds: Long = System.currentTimeMillis() / MILLIS): List<Course> {
        val semester = SemesterSelector.currentSemester(semesters.getVisibleSemesters(orgId).first(), nowSeconds)
        val ofSemester = semester?.let { courses.getCoursesForSemester(it.id, orgId).first() }.orEmpty()
        return (ofSemester + courses.getStudyGroups(orgId).first()).distinctBy { it.id }
    }

    private companion object {
        const val MILLIS = 1_000L
    }
}

/**
 * The threads of all current courses in one list, newest activity first: the
 * stored ones at once, then the server's. Stud.IP has no route across courses,
 * so each course is asked, a few at a time.
 */
class ForumOverviewViewModel(
    private val syncService: ForumSyncService,
    private val stores: ForumStores,
    private val forumCourses: ForumCourses,
    private val hiddenAuthors: HiddenAuthorRepository,
    private val orgId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(ForumOverviewUiState())

    /** What the overview shows. */
    val state = _state.asStateFlow()

    private var courses: List<Course> = emptyList()
    private var stored: List<ForumDiscussion> = emptyList()
    private var hiddenAuthorIds: Set<String> = emptySet()
    private var hiddenPostings: Map<String, Int> = emptyMap()

    /** What each course last answered; null until every course was asked once. */
    private var results: Map<String, ForumSyncResult>? = null
    private var loadJob: Job? = null

    /** When every course answered last, in epoch milliseconds. */
    private var completedAt: Long? = null

    /** Course of the thread opened from the home widget: reading it moves its counts. */
    private var openedCourseId: String? = null

    /** Which courses to ask once the running load is through; null when nothing waits. */
    private var waiting: ((Course) -> Boolean)? = null

    /** Asks every course again. */
    fun load() = loadCourses { true }

    /** Asks one course again, after one of its threads was read: that moved its counts. */
    fun reload(courseId: String) {
        val firstLoadDue = results == null && loadJob?.isActive != true
        if (firstLoadDue) load() else loadCourses { it.id == courseId }
    }

    /**
     * Runs whenever the home widget appears. The home tab comes and goes far
     * more often than the page, so within a few minutes only what is stored is
     * read again; that includes what the forum pages fetched meanwhile.
     */
    fun appearAsWidget(nowMillis: Long = System.currentTimeMillis()) {
        val opened = openedCourseId
        openedCourseId = null
        val isFresh = completedAt?.let { nowMillis - it < WIDGET_FRESHNESS_MILLIS } == true
        when {
            opened != null -> reload(opened)
            isFresh -> loadCourses { false }
            else -> load()
        }
    }

    /** Notes that the home widget opens a thread of [courseId]. */
    fun willOpen(courseId: String) {
        openedCourseId = courseId
    }

    fun onSearchChange(text: String) = change { it.copy(searchText = text) }

    fun onScopeChange(scope: ForumScope) = change { it.copy(scope = scope) }

    fun onOnlyUnreadChange(onlyUnread: Boolean) = change { it.copy(onlyUnread = onlyUnread) }

    private fun change(change: (ForumOverviewUiState) -> ForumOverviewUiState) {
        _state.update(change)
        show()
    }

    private fun loadCourses(isAsked: (Course) -> Boolean) {
        if (loadJob?.isActive == true) {
            val earlier = waiting
            waiting = { course -> earlier?.invoke(course) == true || isAsked(course) }
            return
        }
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isRefreshing = true) }
            var next: ((Course) -> Boolean)? = isAsked
            while (next != null) {
                loadOnce(next)
                next = waiting
                waiting = null
            }
            _state.update { it.copy(isRefreshing = false) }
        }
    }

    private suspend fun loadOnce(isAsked: (Course) -> Boolean) {
        val startedAt = System.currentTimeMillis()
        courses = forumCourses.current(orgId)
        readStore()
        show()
        val answers = ask(courses.filter(isAsked))
        results = (results.orEmpty() + answers).filterKeys { id -> courses.any { it.id == id } }
        readStore()
        show()
        val askedAll = courses.isNotEmpty() && courses.all(isAsked)
        if (askedAll && ForumSyncResult.Failed !in answers.values) completedAt = startedAt
    }

    private suspend fun ask(asked: List<Course>): Map<String, ForumSyncResult> = coroutineScope {
        val permits = Semaphore(COURSES_AT_ONCE)
        asked.map { course ->
            async { permits.withPermit { course.id to syncService.syncMarkedDiscussions(course.id, orgId) } }
        }.awaitAll().toMap()
    }

    private suspend fun readStore() {
        hiddenAuthorIds = hiddenAuthors.all(orgId).mapTo(mutableSetOf()) { it.authorId }
        hiddenPostings = stores.postings.countsBy(hiddenAuthorIds, orgId)
        stored = courses.flatMap { stores.discussions.ofCourse(it.id, orgId) }
    }

    private fun show() = _state.update { it.copy(content = contentFor(it)) }

    private fun contentFor(state: ForumOverviewUiState): ForumOverviewContent {
        val answers = results?.values
        val webOnly = answers.orEmpty().count { it == ForumSyncResult.Denied || it == ForumSyncResult.Missing }
        val failed = answers.orEmpty().any { it == ForumSyncResult.Failed }
        return when {
            stored.isNotEmpty() -> threads(state, failed, webOnly)
            answers == null -> ForumOverviewContent.Loading
            failed -> ForumOverviewContent.Error
            webOnly > 0 && webOnly == answers.size -> ForumOverviewContent.WebOnly
            else -> threads(state, isStale = false, webOnly)
        }
    }

    private fun threads(state: ForumOverviewUiState, isStale: Boolean, webOnly: Int): ForumOverviewContent.Threads {
        val titles = courses.associate { it.id to it.displayTitle }
        val visible = stored.filter { it.authorId == null || it.authorId !in hiddenAuthorIds }
        val scoped = visible.filter { it.isIn(state.scope) }
        val found = scoped.filter { it.isFound(state.searchText.trim(), titles[it.courseId]) }
        val shown = found.sortedByDescending { it.activityAt }
            .map { ForumThreadItem.of(it, hiddenPostings[it.id] ?: 0, titles[it.courseId]) }
            .filter { !state.onlyUnread || it.unreadCount > 0 }
        val empty = when {
            shown.isNotEmpty() -> null
            scoped.isEmpty() -> emptyScope(state.scope, hasVisible = visible.isNotEmpty())
            found.isEmpty() -> ForumOverviewEmpty.NoMatches
            else -> ForumOverviewEmpty.NothingUnread
        }
        return ForumOverviewContent.Threads(shown, empty, isStale, webOnly)
    }

    private fun emptyScope(scope: ForumScope, hasVisible: Boolean): ForumOverviewEmpty = when {
        stored.isEmpty() -> ForumOverviewEmpty.NoThreads
        !hasVisible -> ForumOverviewEmpty.OnlyHidden
        scope == ForumScope.Mine -> ForumOverviewEmpty.NothingMine
        else -> ForumOverviewEmpty.NothingSubscribed
    }

    private fun ForumDiscussion.isFound(needle: String, courseTitle: String?): Boolean =
        needle.isEmpty() || matches(needle) || courseTitle?.contains(needle, ignoreCase = true) == true

    private fun ForumDiscussion.isIn(scope: ForumScope): Boolean = when (scope) {
        ForumScope.All -> true
        ForumScope.Mine -> isMine
        ForumScope.Subscribed -> isSubscribed
    }

    private companion object {
        /** Enough to be quick with a full timetable, few enough not to trip a site's request limit. */
        const val COURSES_AT_ONCE = 4

        /** How long the home widget goes by the last answers. */
        const val WIDGET_FRESHNESS_MILLIS = 5 * 60 * 1_000L
    }
}
