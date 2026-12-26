// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.catalogue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.PendingEnrolment
import de.studapp2.open.core.domain.PendingEnrolmentPolicy
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.SemesterSelector
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CatalogueRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.util.launchWrite
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Course-catalogue search + VV-tree browse. Debounced full-text search and a
 * study-area tree browser, both scoped to a selected semester (mirrors iOS).
 * Results are memory-only.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class CatalogueViewModel(
    private val orgId: String,
    private val repository: CatalogueRepository,
    private val prefs: AppPreferences,
    private val courses: CourseRepository,
    private val now: () -> Long = { System.currentTimeMillis() / 1000 },
) : ViewModel() {

    // ── Enrolment of the opened catalogue course ───────────────────────────────

    private val _isMember = MutableStateFlow(false)

    /**
     * `true` once a membership read showed that the person takes part in the
     * course the detail shows. `false` until then – a failed read never claims
     * a membership.
     */
    val isMember: StateFlow<Boolean> = _isMember.asStateFlow()

    /** The course [isMember] speaks about; an answer for another one is not shown. */
    private var membershipCourseId: String? = null

    /**
     * Follows the enrolment from now on: the person is about to leave for the
     * Stud.IP web page, where a waiting list or a draw may keep them for days.
     * The background run watches for the place from here on.
     */
    fun follow(course: Course) {
        viewModelScope.launchWrite {
            val followed = PendingEnrolmentPolicy.adding(
                PendingEnrolment(
                    courseId = course.id,
                    courseTitle = course.displayTitle,
                    startedAt = now(),
                ),
                to = prefs.pendingEnrolments(orgId).first(),
            )
            prefs.setPendingEnrolments(orgId, followed)
        }
    }

    /**
     * Reads whether the person is a member by now – on opening the detail and
     * on coming back from the browser. A membership ends the following; a
     * failed read changes nothing and leaves the course to the background run.
     */
    fun refreshMembership(courseId: String) {
        if (membershipCourseId != courseId) _isMember.value = false
        membershipCourseId = courseId
        viewModelScope.launchWrite {
            val enrolled = courses.enrolledCourseIds(orgId) ?: return@launchWrite
            val isMember = courseId in enrolled
            if (membershipCourseId == courseId) _isMember.value = isMember
            if (isMember) {
                prefs.setPendingEnrolments(
                    orgId,
                    PendingEnrolmentPolicy.removing(
                        courseIds = setOf(courseId),
                        from = prefs.pendingEnrolments(orgId).first(),
                    ),
                )
            }
        }
    }

    /** Forgets the membership of the course whose detail was just closed. */
    fun clearMembership() {
        membershipCourseId = null
        _isMember.value = false
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    // ── Semester scope ─────────────────────────────────────────────────────────
    private val _semesters = MutableStateFlow<List<Semester>>(emptyList())
    val semesters: StateFlow<List<Semester>> = _semesters.asStateFlow()

    private val _selectedSemesterId = MutableStateFlow<String?>(null)
    val selectedSemesterId: StateFlow<String?> = _selectedSemesterId.asStateFlow()

    val selectedSemesterTitle: StateFlow<String?> =
        combine(_semesters, _selectedSemesterId) { sems, id ->
            sems.firstOrNull { it.id == id }?.title
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var semestersJob: Job? = null

    init {
        loadMissingSemesters()
    }

    /** Loads the semesters unless they are known or on their way, so a retry after an offline start gets them. */
    private fun loadMissingSemesters() {
        if (_semesters.value.isNotEmpty() || semestersJob?.isActive == true) return
        semestersJob = viewModelScope.launch {
            // A failed lookup leaves the picker empty; it must not take the app down.
            val sems = suspendCatching { repository.semesters(orgId) }.getOrDefault(emptyList())
            _semesters.value = sems
            // Forward-looking default, matching the iOS catalogue (a browser ahead
            // of enrolment wants the upcoming semester pre-selected).
            _selectedSemesterId.value =
                SemesterSelector.defaultSemester(sems, System.currentTimeMillis() / 1000)?.id
        }
    }

    /**
     * User-driven semester change. Re-runs search (via the reactive flow) and
     * resets the browse tree to root, scoping it to the new semester. The reset
     * mirrors iOS: a node several levels deep may be pruned away under the new
     * semester, so popping to root is less surprising than landing in an empty
     * branch half-way down.
     */
    fun selectSemester(id: String) {
        if (_semesters.value.none { it.id == id }) return
        _selectedSemesterId.value = id
        _path.value = emptyList()
        loadTree()
    }

    // ── Search ───────────────────────────────────────────────────────────────
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    /** Search outcome. Failures surface as [SearchUiState.Error] – never masked as empty. */
    sealed interface SearchUiState {
        data object Idle : SearchUiState
        data class Results(val courses: List<Course>) : SearchUiState
        data object Empty : SearchUiState
        data object Error : SearchUiState
    }

    /** Bumped to re-trigger the reactive search after an error (Retry affordance). */
    private val searchRetryState = MutableStateFlow(0)

    val searchState: StateFlow<SearchUiState> =
        combine(_query, _selectedSemesterId, searchRetryState) { q, sem, retry ->
            Triple(q, sem, retry)
        }
            .debounce(300)
            .distinctUntilChanged()
            .mapLatest { (q, sem, _) ->
                val trimmed = q.trim()
                if (trimmed.length < 3) {
                    _searching.value = false
                    SearchUiState.Idle
                } else {
                    _searching.value = true
                    val state = suspendCatching { repository.searchCourses(trimmed, orgId, sem) }
                        .fold(
                            onSuccess = { found ->
                                // Paged answers can repeat a course; a repeated id is a
                                // duplicate LazyColumn key and crashes the list.
                                val unique = found.distinctBy { it.id }
                                if (unique.isEmpty()) SearchUiState.Empty else SearchUiState.Results(unique)
                            },
                            onFailure = { SearchUiState.Error },
                        )
                    _searching.value = false
                    state
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState.Idle)

    fun setQuery(value: String) {
        _query.value = value
    }

    /** Re-runs the current search after an error (drives the Retry affordance). */
    fun retrySearch() {
        loadMissingSemesters()
        searchRetryState.value += 1
    }

    // ── VV-tree browse ─────────────────────────────────────────────────────────
    private val _path = MutableStateFlow<List<CatalogueNode>>(emptyList())
    val path: StateFlow<List<CatalogueNode>> = _path.asStateFlow()

    private val _nodes = MutableStateFlow<List<CatalogueNode>>(emptyList())
    val nodes: StateFlow<List<CatalogueNode>> = _nodes.asStateFlow()

    private val _nodeCourses = MutableStateFlow<List<Course>>(emptyList())
    val nodeCourses: StateFlow<List<Course>> = _nodeCourses.asStateFlow()

    private val _treeLoading = MutableStateFlow(false)
    val treeLoading: StateFlow<Boolean> = _treeLoading.asStateFlow()

    /** True when the last tree load failed; the view shows an error + retry. */
    private val _treeError = MutableStateFlow(false)
    val treeError: StateFlow<Boolean> = _treeError.asStateFlow()

    /**
     * Lazily loads the tree's first level on the first browse render. The view
     * calls this whenever the search field is empty (no inner mode toggle any
     * more – the field auto-switches like iOS).
     */
    fun ensureTreeLoaded() {
        val treeEmpty = _nodes.value.isEmpty() && _nodeCourses.value.isEmpty() && _path.value.isEmpty()
        val idle = !_treeLoading.value && !_treeError.value
        if (treeEmpty && idle) {
            loadTree()
        }
    }

    fun enterNode(node: CatalogueNode) {
        _path.value = _path.value + node
        loadTree()
    }

    /** Returns false when already at the root (caller may then close the browser). */
    fun treeBack(): Boolean {
        if (_path.value.isEmpty()) return false
        _path.value = _path.value.dropLast(1)
        loadTree()
        return true
    }

    /** Re-runs the current tree level after an error (drives the Retry affordance). */
    fun retryTree() {
        loadMissingSemesters()
        loadTree()
    }

    // The level load in flight. A newer load cancels it: otherwise a slow answer
    // for the level the user just left would overwrite the one now shown.
    private var treeJob: Job? = null

    private fun loadTree() {
        treeJob?.cancel()
        treeJob = viewModelScope.launch {
            _treeLoading.value = true
            _treeError.value = false
            // The tree is scoped to the preselected semester.
            semestersJob?.join()
            val semId = _selectedSemesterId.value
            val nodeId = _path.value.lastOrNull()?.id
            val result = suspendCatching {
                val nodes = repository.childNodes(nodeId, semId)
                val courses =
                    if (nodeId != null) repository.coursesAtNode(nodeId, orgId, semId) else emptyList()
                nodes to courses
            }
            // A repository call that ignores cancellation still must not write a stale level.
            ensureActive()
            result.fold(
                onSuccess = { (nodes, courses) ->
                    _nodes.value = nodes.distinctBy { it.id }
                    _nodeCourses.value = courses.distinctBy { it.id }
                },
                onFailure = {
                    // Surface as an error+retry instead of an empty level (a failed
                    // load is otherwise indistinguishable from a genuinely empty one).
                    _nodes.value = emptyList()
                    _nodeCourses.value = emptyList()
                    _treeError.value = true
                },
            )
            _treeLoading.value = false
        }
    }
}
