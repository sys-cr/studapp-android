// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.CoursewarePage
import de.studapp2.open.core.domain.courseware.CoursewarePurpose
import de.studapp2.open.core.domain.courseware.CoursewareRepository
import de.studapp2.open.core.domain.courseware.CoursewareResult
import de.studapp2.open.core.domain.courseware.CoursewareTree
import de.studapp2.open.core.domain.courseware.CoursewareUnit
import de.studapp2.open.core.domain.courseware.CoursewareWebLink
import de.studapp2.open.core.repository.FileRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.OutputStream

/** Where the person is inside a course's Courseware. */
sealed interface CoursewareDestination {
    /** The list of units. */
    data object Units : CoursewareDestination

    /** One page of a unit. */
    data class Page(val unitId: String, val elementId: String) : CoursewareDestination
}

/** The unit list. */
sealed interface CoursewareUnitsState {
    data object Loading : CoursewareUnitsState

    /** [stale]: shown from this session because the instance could not be asked. */
    data class Loaded(val units: List<CoursewareUnit>, val stale: Boolean) : CoursewareUnitsState

    data class Failed(val failure: CoursewareFailure) : CoursewareUnitsState
}

/** The open page. */
sealed interface CoursewarePageState {
    data object Loading : CoursewarePageState

    /** [stale]: the session's earlier answer, the instance could not be asked. */
    data class Loaded(val page: CoursewarePage, val stale: Boolean) : CoursewarePageState

    /** Locked by the lecturers (`can-visit: false`); its content is not loaded. */
    data class Locked(val title: String) : CoursewarePageState

    /** A Courseware task; worked on in the web. */
    data class Task(val title: String) : CoursewarePageState

    /** `403`/`404`: withdrawn or never there. */
    data object Gone : CoursewarePageState

    data class Failed(val failure: CoursewareFailure) : CoursewarePageState
}

/** What the screen shows. */
data class CoursewareUiState(
    val stack: List<CoursewareDestination> = listOf(CoursewareDestination.Units),
    val units: CoursewareUnitsState = CoursewareUnitsState.Loading,
    val unitsRefreshing: Boolean = false,
    val tree: CoursewareTree? = null,
    val treeStale: Boolean = false,
    val page: CoursewarePageState = CoursewarePageState.Loading,
) {
    val destination: CoursewareDestination get() = stack.last()

    /** The unit of the open page. */
    val unit: CoursewareUnit?
        get() = (destination as? CoursewareDestination.Page)?.let { page ->
            (units as? CoursewareUnitsState.Loaded)?.units?.firstOrNull { it.id == page.unitId }
        }
}

/** Why a file cannot be opened right away. */
sealed interface CoursewareFileCheck {
    /** Ready to download. */
    data class Ready(val file: FileRef) : CoursewareFileCheck

    /** Large on a metered network; ask first. */
    data class Confirm(val file: FileRef) : CoursewareFileCheck

    /** Above what the app loads; the web shows it. */
    data object TooLarge : CoursewareFileCheck

    /** The instance does not let the person download it, or it is gone. */
    data object Unavailable : CoursewareFileCheck

    /** The instance could not be asked. */
    data object Failed : CoursewareFileCheck
}

/**
 * Runs the Courseware of one course: its units, the tree of the open unit
 * and the open page. Every opening of a page asks the instance; the tree is
 * revalidated whenever a unit is entered.
 *
 * @param images Loads internal pictures (in memory only).
 * @param isMetered Whether the active network is metered (asked per file).
 * @param startUnitId The course's only unit, opened without the unit list before it.
 * @param lastPage The page that was open when the system ended the app.
 */
class CoursewareViewModel(
    private val repository: CoursewareRepository,
    private val files: FileRepository,
    private val courseId: String,
    private val orgId: String,
    val images: CoursewareImageLoader,
    private val isMetered: () -> Boolean,
    startUnitId: String? = null,
    lastPage: CoursewareDestination.Page? = null,
) : ViewModel() {
    private val _state = MutableStateFlow(CoursewareUiState())

    /** What the screen shows. */
    val state: StateFlow<CoursewareUiState> = _state.asStateFlow()

    private var pageJob: Job? = null
    private var loadedTreeUnit: String? = null

    init {
        viewModelScope.launch {
            loadUnits(force = false)
            val start = lastPage ?: startUnitId?.let(::unitById)?.let { CoursewareDestination.Page(it.id, it.rootId) }
            if (start != null && unitById(start.unitId) != null) {
                // Opened straight into its only unit: back leaves Courseware instead of showing a one-row list.
                val before = if (startUnitId == null) listOf(CoursewareDestination.Units) else emptyList()
                _state.update { it.copy(stack = before + start) }
                loadCurrent()
            }
        }
    }

    // ── Units ───────────────────────────────────────────────────────────────

    /** Asks for the units again (retry, pull to refresh). */
    fun refreshUnits() {
        viewModelScope.launch {
            _state.update { it.copy(unitsRefreshing = true) }
            loadUnits(force = true)
            _state.update { it.copy(unitsRefreshing = false) }
        }
    }

    private suspend fun loadUnits(force: Boolean) {
        val current = _state.value.units
        if (current !is CoursewareUnitsState.Loaded) _state.update { it.copy(units = CoursewareUnitsState.Loading) }
        val units = when (val result = repository.units(courseId, force)) {
            is CoursewareResult.Fresh -> CoursewareUnitsState.Loaded(result.value, stale = false)
            is CoursewareResult.Stale -> CoursewareUnitsState.Loaded(result.value, stale = true)
            is CoursewareResult.Failed -> CoursewareUnitsState.Failed(result.failure)
        }
        _state.update { it.copy(units = units) }
    }

    private fun unitById(id: String): CoursewareUnit? =
        (_state.value.units as? CoursewareUnitsState.Loaded)?.units?.firstOrNull { it.id == id }

    /** Opens [unit] at its root page; a locked root stays closed. */
    fun openUnit(unit: CoursewareUnit) {
        loadedTreeUnit = null
        push(CoursewareDestination.Page(unit.id, unit.rootId))
    }

    // ── Navigation ──────────────────────────────────────────────────────────

    /**
     * Moves to [elementId] in place: previous and next, the table of contents,
     * sub-pages and links alike, so reading a long unit stacks up no pages
     * and back leads out of the unit.
     */
    fun goTo(elementId: String) {
        val unitId = currentUnitId() ?: return
        _state.update { it.copy(stack = it.stack.dropLast(1) + CoursewareDestination.Page(unitId, elementId)) }
        loadCurrent()
    }

    /** One step back; false when there is nothing left to go back to. */
    fun back(): Boolean {
        if (_state.value.stack.size <= 1) return false
        _state.update { it.copy(stack = it.stack.dropLast(1)) }
        if (_state.value.destination is CoursewareDestination.Page) loadCurrent()
        return true
    }

    /** Asks for the open page (and the tree) again. */
    fun retry() {
        loadedTreeUnit = null
        loadCurrent()
    }

    private fun push(destination: CoursewareDestination) {
        _state.update { it.copy(stack = it.stack + destination) }
        loadCurrent()
    }

    private fun currentUnitId(): String? = (_state.value.destination as? CoursewareDestination.Page)?.unitId

    private fun loadCurrent() {
        val destination = _state.value.destination as? CoursewareDestination.Page ?: return
        pageJob?.cancel()
        _state.update { it.copy(page = CoursewarePageState.Loading) }
        pageJob = viewModelScope.launch {
            val unit = unitById(destination.unitId)
            if (unit == null) {
                _state.update { it.copy(page = CoursewarePageState.Gone) }
                return@launch
            }
            val tree = treeFor(unit) ?: return@launch
            loadPage(tree, destination.elementId)
        }
    }

    /** The unit's tree; asked conditionally once per entry into the unit. */
    private suspend fun treeFor(unit: CoursewareUnit): CoursewareTree? {
        val held = _state.value.tree?.takeIf { it.unitId == unit.id && loadedTreeUnit == unit.id }
        if (held != null) return held
        return when (val result = repository.tree(unit)) {
            is CoursewareResult.Fresh -> result.value.also { setTree(unit.id, it, stale = false) }
            is CoursewareResult.Stale -> result.value.also { setTree(unit.id, it, stale = true) }
            is CoursewareResult.Failed -> {
                val page = if (result.failure.withdrawsAccess) {
                    CoursewarePageState.Gone
                } else {
                    CoursewarePageState.Failed(result.failure)
                }
                _state.update { it.copy(page = page, tree = null) }
                null
            }
        }
    }

    private fun setTree(unitId: String, tree: CoursewareTree, stale: Boolean) {
        loadedTreeUnit = unitId
        _state.update { it.copy(tree = tree, treeStale = stale) }
    }

    private suspend fun loadPage(tree: CoursewareTree, elementId: String) {
        val element = tree.element(elementId)
        if (element == null) {
            _state.update { it.copy(page = CoursewarePageState.Gone) }
            return
        }
        // The lecturers' lock is respected although the API would hand out the content.
        lockedOrTask(element)?.let { blocked ->
            _state.update { it.copy(page = blocked) }
            return
        }
        val result = repository.page(elementId)
        val page = when (result) {
            is CoursewareResult.Fresh -> pageState(result.value, stale = false)
            is CoursewareResult.Stale -> pageState(result.value, stale = true)
            is CoursewareResult.Failed -> failedPage(result.failure)
        }
        _state.update { it.copy(page = page) }
        // The page is gone; the tree may have changed with it.
        if (page == CoursewarePageState.Gone) reloadTree(tree.unitId)
    }

    /** Asks for the tree again beside a page that is gone; the page's own message stays. */
    private suspend fun reloadTree(unitId: String) {
        loadedTreeUnit = null
        val unit = unitById(unitId) ?: return
        when (val result = repository.tree(unit)) {
            is CoursewareResult.Fresh -> setTree(unitId, result.value, stale = false)
            is CoursewareResult.Stale -> setTree(unitId, result.value, stale = true)
            is CoursewareResult.Failed -> _state.update { it.copy(tree = null) }
        }
    }

    private fun lockedOrTask(element: CoursewareElement): CoursewarePageState? = when {
        !element.canVisit -> CoursewarePageState.Locked(element.title)
        element.purpose == CoursewarePurpose.Task -> CoursewarePageState.Task(element.title)
        else -> null
    }

    private fun pageState(page: CoursewarePage, stale: Boolean): CoursewarePageState =
        lockedOrTask(page.element) ?: CoursewarePageState.Loaded(page, stale)

    private fun failedPage(failure: CoursewareFailure): CoursewarePageState =
        if (failure.withdrawsAccess) CoursewarePageState.Gone else CoursewarePageState.Failed(failure)

    // ── Web ─────────────────────────────────────────────────────────────────

    /** The web path of the open page (or of [elementId] in the open unit). */
    fun webPath(elementId: String? = null): String? {
        val destination = _state.value.destination as? CoursewareDestination.Page
        val unitId = destination?.unitId ?: return null
        return CoursewareWebLink.pagePath(unitId, courseId, elementId ?: destination.elementId)
    }

    /** The web path of [unit]'s root page. */
    fun webPath(unit: CoursewareUnit): String? = CoursewareWebLink.pagePath(unit.id, courseId, unit.rootId)

    // ── Files ───────────────────────────────────────────────────────────────

    /**
     * Whether [fileId] can be opened: downloadable, at most [MEDIA_LIMIT]
     * for audio and video, and a question first above [CONFIRM_FROM] on a
     * metered network.
     */
    suspend fun checkFile(fileId: String, kind: CoursewareFileKind?): CoursewareFileCheck {
        val info = when (val result = repository.file(fileId)) {
            is CoursewareResult.Fresh -> result.value
            is CoursewareResult.Stale -> result.value
            is CoursewareResult.Failed -> return failedCheck(result.failure)
        }
        return when {
            !info.isDownloadable -> CoursewareFileCheck.Unavailable
            kind.isMedia && info.size > MEDIA_LIMIT -> CoursewareFileCheck.TooLarge
            info.size >= CONFIRM_FROM && isMetered() -> CoursewareFileCheck.Confirm(info.toFileRef(courseId, orgId))
            else -> CoursewareFileCheck.Ready(info.toFileRef(courseId, orgId))
        }
    }

    private val CoursewareFileKind?.isMedia: Boolean
        get() = this == CoursewareFileKind.Audio || this == CoursewareFileKind.Video

    private fun failedCheck(failure: CoursewareFailure): CoursewareFileCheck =
        if (failure.withdrawsAccess) CoursewareFileCheck.Unavailable else CoursewareFileCheck.Failed

    /** Streams [file] into the sink through the authenticated file route. */
    suspend fun download(file: FileRef, openSink: (String) -> OutputStream): Boolean =
        files.downloadContent(file, openSink)

    companion object {
        /** Largest audio or video the app loads (150 MB). */
        const val MEDIA_LIMIT = 150L * 1_000 * 1_000

        /** From this size a metered network asks first (50 MB). */
        const val CONFIRM_FROM = 50L * 1_000 * 1_000
    }
}
