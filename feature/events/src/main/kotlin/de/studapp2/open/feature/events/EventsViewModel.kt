// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.SemesterSelector
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.EventPlaceRepository
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.ScheduleRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

sealed interface EventsUiState {
    data object Loading : EventsUiState
    data class Loaded(val events: List<Event>) : EventsUiState

    /** Load failure. Carries no detail: an exception message is not a user-facing text. */
    data object Error : EventsUiState
}

/** Load state of the timetable, shown while the selected semester has no slots yet. */
enum class ScheduleStatus { READY, LOADING, FAILED }

@OptIn(ExperimentalCoroutinesApi::class)
class EventsViewModel(
    private val repository: EventRepository,
    private val scheduleRepository: ScheduleRepository,
    private val courseRepository: CourseRepository,
    private val semesterRepository: SemesterRepository,
    private val orgId: String,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val eventPlaces: EventPlaceRepository = EventPlaceRepository { emptyList() },
) : ViewModel() {

    /** The rooms of [event] from the site's places route; empty keeps the free-text room. */
    suspend fun places(event: Event): List<EventPlace> = eventPlaces.places(event.id)

    /** Gives the course behind a timetable block one of the scheme's tones. */
    fun setCourseColor(courseId: String, group: Int) {
        viewModelScope.launch { suspendCatching { courseRepository.setCourseColor(courseId, orgId, group) } }
    }

    /**
     * Course id → the user's Stud.IP group colour, so a timetable block uses the
     * same hue as that course everywhere else in the app (course list, home cards,
     * files). Without it the grid falls back to hashing the id, which yields a
     * different colour for the same course.
     */
    val courseAccents: StateFlow<Map<String, Int?>> = courseRepository
        .getAllCourses(orgId)
        .map { courses -> courses.associate { it.id to it.colorGroup } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    // Computed per-subscription (not once at construction) so the visible
    // window tracks wall-clock after the app has been backgrounded.
    private fun nowSec() = clock.millis() / 1000

    /**
     * Whether the past sessions are unfolded below the upcoming ones. Shared by
     * the menu entry and the row at the end of the list, so both say the same.
     */
    private val _showPast = MutableStateFlow(false)
    val showPast: StateFlow<Boolean> = _showPast.asStateFlow()
    fun toggleShowPast() {
        _showPast.value = !_showPast.value
    }

    /** Bumped to ask the list to scroll to today (menu "jump to today"). */
    private val _jumpToday = MutableStateFlow(0)
    val jumpToday: StateFlow<Int> = _jumpToday.asStateFlow()
    fun jumpToToday() {
        _jumpToday.value++
    }

    /** The list took the request, so coming back to it does not scroll again. */
    fun jumpHandled() {
        _jumpToday.value = 0
    }

    private enum class EventsSync { RUNNING, DONE, FAILED }

    /** Where the events sync stands: only after a complete one does an empty store mean "none". */
    private val eventsSync = MutableStateFlow(EventsSync.RUNNING)

    /** Bumped to read the store again after it failed. */
    private val retries = MutableStateFlow(0)

    // Cache first, like iOS: stored sessions show at once, and only an empty
    // store waits for the sync with the loading state or reports its failure.
    val uiState: StateFlow<EventsUiState> = retries
        .flatMapLatest { storedEvents().catch { emit(EventsUiState.Error) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EventsUiState.Loading)

    private fun storedEvents(): Flow<EventsUiState> {
        val window = eventListWindow(nowSec())
        return repository.getEventsInRange(window.from, window.until, orgId).combine(eventsSync) { events, sync ->
            when {
                events.isNotEmpty() || sync == EventsSync.DONE -> EventsUiState.Loaded(events)
                sync == EventsSync.RUNNING -> EventsUiState.Loading
                else -> EventsUiState.Error
            }
        }
    }

    /** Visible semesters for the timetable picker. */
    val semesters: StateFlow<List<Semester>> = semesterRepository.getVisibleSemesters(orgId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val chosenSemesterId = MutableStateFlow<String?>(null)

    /** Semester whose timetable is shown: the user's choice, else the current semester. */
    val selectedSemester: StateFlow<Semester?> = combine(semesters, chosenSemesterId) { sems, chosen ->
        sems.firstOrNull { it.id == chosen } ?: SemesterSelector.currentSemester(sems, nowSec())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Weekly recurring slots (course dates and personal entries) of the selected semester. */
    val slots: StateFlow<List<ScheduleSlot>> = selectedSemester
        .flatMapLatest { sem -> sem?.let { scheduleRepository.getSlots(orgId, it.id) } ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _scheduleStatus = MutableStateFlow(ScheduleStatus.READY)

    /** Whether the selected semester's timetable is still loading or failed to load. */
    val scheduleStatus: StateFlow<ScheduleStatus> = _scheduleStatus.asStateFlow()

    init {
        viewModelScope.launch { syncEvents() }
        viewModelScope.launch {
            // Semesters normally arrive with the first sync after login; fetch them if that has not happened.
            if (semesterRepository.getVisibleSemesters(orgId).first().isEmpty()) {
                suspendCatching { semesterRepository.syncSemesters(orgId) }
            }
        }
        viewModelScope.launch {
            selectedSemester.filterNotNull().distinctUntilChangedBy { it.id }.collect { syncSchedule(it) }
        }
    }

    /** Shows the timetable of [semesterId]; its slots are fetched on the first selection. */
    fun selectSemester(semesterId: String) {
        chosenSemesterId.value = semesterId
    }

    private suspend fun syncSchedule(semester: Semester) {
        _scheduleStatus.value = ScheduleStatus.LOADING
        val result = suspendCatching { scheduleRepository.syncSchedule(orgId, semester) }
        _scheduleStatus.value = if (result.isSuccess) ScheduleStatus.READY else ScheduleStatus.FAILED
    }

    private suspend fun syncEvents() {
        eventsSync.value = EventsSync.RUNNING
        val result = suspendCatching { repository.syncEvents(orgId) }
        eventsSync.value = if (result.isSuccess) EventsSync.DONE else EventsSync.FAILED
    }

    private val refreshFailures = Channel<Unit>(Channel.CONFLATED)

    /** One signal per refresh that failed while the list shows what it had before. */
    val refreshFailed: Flow<Unit> = refreshFailures.receiveAsFlow()

    fun refresh() {
        if (uiState.value is EventsUiState.Error) retries.update { it + 1 }
        viewModelScope.launch {
            syncEvents()
            val keptList = uiState.value is EventsUiState.Loaded
            if (eventsSync.value == EventsSync.FAILED && keptList) refreshFailures.send(Unit)
        }
        selectedSemester.value?.let { viewModelScope.launch { syncSchedule(it) } }
    }
}
