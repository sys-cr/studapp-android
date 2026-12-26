// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.AnnouncementEditError
import de.studapp2.open.core.domain.AnnouncementEditResult
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseCardSetting
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.core.domain.Lecturer
import de.studapp2.open.core.domain.LecturerSendError
import de.studapp2.open.core.domain.LecturerSendResult
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.SemesterSelector
import de.studapp2.open.core.domain.mergedWithCardDefaults
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.EventPlaceRepository
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.core.util.RunningKeys
import de.studapp2.open.core.util.launchWrite
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface CoursesUiState {
    data object Loading : CoursesUiState
    data class Loaded(val courses: List<Course>) : CoursesUiState

    /** Load failure. Carries no detail: an exception message is not a user-facing text. */
    data object Error : CoursesUiState
}

class CoursesViewModel(
    private val courseRepository: CourseRepository,
    private val semesterRepository: SemesterRepository,
    private val announcementRepository: AnnouncementRepository,
    private val eventRepository: EventRepository,
    private val messageRepository: MessageRepository,
    private val appPreferences: AppPreferences,
    private val orgId: String,
    private val eventPlaces: EventPlaceRepository = EventPlaceRepository { emptyList() },
) : ViewModel() {

    /** The rooms of [event] from the site's places route; empty keeps the free-text room. */
    suspend fun places(event: Event): List<EventPlace> = eventPlaces.places(event.id)

    /** What the lecturer composer is composing. */
    enum class ComposerMode { Announcement, MassMail }

    /**
     * Lifecycle of the lecturer composer (announcement + Rundmail share it).
     * A successful send is not among them but a [ComposerDone], which names its
     * composer: this ViewModel is shared, and the next composer must not take
     * the confirmation for its own and close at once.
     */
    sealed interface AnnounceState {
        data object Idle : AnnounceState
        data object Sending : AnnounceState

        /** Send failed for a specific [reason], surfaced to the composer. */
        data class Error(val reason: LecturerSendError) : AnnounceState
    }

    /** The text of a composer is sent or saved. [recipientCount] is null when the backend reports no count. */
    data class ComposerDone(val composerId: String, val recipientCount: Int? = null)

    private val _announceState = MutableStateFlow<AnnounceState>(AnnounceState.Idle)
    val announceState: StateFlow<AnnounceState> = _announceState.asStateFlow()

    // The composer on screen; the send and save states belong to it.
    private var composerId: String? = null

    private val _composerDone = MutableStateFlow<ComposerDone?>(null)

    /**
     * The composer that finished last. It stays set, so a composer recreated
     * while its text is on the way, e.g. by a rotation, still learns of it.
     */
    val composerDone: StateFlow<ComposerDone?> = _composerDone.asStateFlow()

    /** The composer [id] is on screen: a new one starts clean, a recreated one keeps its state. */
    fun openComposer(id: String) {
        if (composerId == id) return
        composerId = id
        if (_announceState.value !is AnnounceState.Sending) _announceState.value = AnnounceState.Idle
        resetAnnouncementEdit()
    }

    private fun finish(composer: String?, recipientCount: Int? = null) {
        if (composer != null) _composerDone.value = ComposerDone(composer, recipientCount)
    }

    private fun sendInFlight(): Boolean = _announceState.value is AnnounceState.Sending

    /** Routes the composer submit to mass-mail or announcement creation. */
    fun submitComposer(isMassMail: Boolean, courseId: String, title: String, body: String, expiresAt: Long?) {
        if (isMassMail) sendMassMail(courseId, title, body) else createAnnouncement(courseId, title, body, expiresAt)
    }

    /** Posts a course announcement (`POST /courses/{id}/news`), teaching-only. */
    fun createAnnouncement(courseId: String, title: String, content: String, expiresAt: Long?) {
        if (title.isBlank() || content.isBlank() || sendInFlight()) return
        val composer = composerId
        _announceState.value = AnnounceState.Sending
        viewModelScope.launch {
            // The announcement endpoint does not return a participant count.
            when (val result = announcementRepository.createCourseAnnouncement(courseId, title, content, expiresAt)) {
                is LecturerSendResult.Sent -> {
                    announceDelivered(composer, null)
                    suspendCatching { announcementRepository.syncAnnouncements(orgId) }
                }
                is LecturerSendResult.Failed ->
                    _announceState.value = AnnounceState.Error(result.error)
            }
        }
    }

    /** Sends a Rundmail to every course member (`POST /messages`), teaching-only. */
    fun sendMassMail(courseId: String, subject: String, body: String) {
        if (subject.isBlank() || body.isBlank() || sendInFlight()) return
        val composer = composerId
        _announceState.value = AnnounceState.Sending
        viewModelScope.launch {
            when (val result = messageRepository.sendCourseMassMail(courseId, subject, body)) {
                is LecturerSendResult.Sent -> announceDelivered(composer, result.recipientCount)
                is LecturerSendResult.Failed -> _announceState.value = AnnounceState.Error(result.error)
            }
        }
    }

    private fun announceDelivered(composer: String?, recipientCount: Int?) {
        _announceState.value = AnnounceState.Idle
        finish(composer, recipientCount)
    }

    /**
     * Lifecycle of editing or deleting one existing announcement. Every state
     * names the announcement it belongs to, so a failure left behind on one
     * announcement never shows on the next one opened.
     */
    sealed interface AnnouncementEditState {
        data object Idle : AnnouncementEditState

        /** A PATCH for [id] is in flight. */
        data class Saving(val id: String) : AnnouncementEditState

        /** A DELETE for [id] is in flight. */
        data class Deleting(val id: String) : AnnouncementEditState

        /** Saving [id] failed; the composer keeps the draft and shows [reason]. */
        data class SaveFailed(val id: String, val reason: AnnouncementEditError) : AnnouncementEditState

        /** Deleting [id] failed for [reason]. */
        data class DeleteFailed(val id: String, val reason: AnnouncementEditError) : AnnouncementEditState
    }

    /** How deleting an announcement ended successfully. */
    enum class AnnouncementEditOutcome {
        /** The announcement is deleted. */
        Deleted,

        /** Deleting found it already gone; the local copy is dropped as well. */
        AlreadyRemoved,
    }

    /** One-shot confirmation of a deletion. */
    data class AnnouncementEditDone(val id: String, val outcome: AnnouncementEditOutcome)

    private val _announcementEditState = MutableStateFlow<AnnouncementEditState>(AnnouncementEditState.Idle)
    val announcementEditState: StateFlow<AnnouncementEditState> = _announcementEditState.asStateFlow()

    private val _announcementEditDone = MutableSharedFlow<AnnouncementEditDone>(extraBufferCapacity = 1)
    val announcementEditDone: SharedFlow<AnnouncementEditDone> = _announcementEditDone.asSharedFlow()

    /** Clears a finished or failed edit, e.g. when an editor opens or an error is dismissed. */
    fun resetAnnouncementEdit() {
        val state = _announcementEditState.value
        if (state !is AnnouncementEditState.Saving && state !is AnnouncementEditState.Deleting) {
            _announcementEditState.value = AnnouncementEditState.Idle
        }
    }

    /**
     * Whether the user may be offered editing [announcement]: it belongs to a
     * course they teach. Stud.IP lets tutors and lecturers of a course edit
     * its announcements and decides each request itself; a refusal arrives
     * as [AnnouncementEditError.Forbidden].
     */
    fun canEditAnnouncement(announcement: Announcement, teaching: Set<String> = teachingState.value): Boolean =
        announcement.courseId?.let { it in teaching } == true

    private val runningEdits = RunningKeys()
    private val editTurn = Mutex()

    /**
     * Saves or deletes announcement [id]. A second tap on it while that runs
     * starts nothing; another announcement waits for its turn, since
     * [announcementEditState] speaks about one at a time.
     */
    private fun edit(id: String, request: suspend () -> Unit) {
        viewModelScope.launch { runningEdits.runOnce(id) { editTurn.withLock { request() } } }
    }

    /** Saves new title, body and visibility end of announcement [id] (`PATCH /news/{id}`). */
    fun saveAnnouncement(id: String, title: String, content: String, expiresAt: Long?) {
        if (title.isBlank() || content.isBlank()) return
        val composer = composerId
        edit(id) {
            _announcementEditState.value = AnnouncementEditState.Saving(id)
            when (val result = announcementRepository.updateAnnouncement(id, orgId, title, content, expiresAt)) {
                AnnouncementEditResult.Done -> {
                    _announcementEditState.value = AnnouncementEditState.Idle
                    finish(composer)
                }
                is AnnouncementEditResult.Failed ->
                    _announcementEditState.value = AnnouncementEditState.SaveFailed(id, result.error)
            }
        }
    }

    /** Deletes announcement [id] (`DELETE /news/{id}`) after the user confirmed it. */
    fun deleteAnnouncement(id: String) {
        edit(id) {
            _announcementEditState.value = AnnouncementEditState.Deleting(id)
            val result = announcementRepository.deleteAnnouncement(id, orgId)
            if (result is AnnouncementEditResult.Failed && result.error != AnnouncementEditError.NotFound) {
                _announcementEditState.value = AnnouncementEditState.DeleteFailed(id, result.error)
            } else {
                // Gone either way: a 404 means someone removed it in the meantime.
                val outcome = if (result == AnnouncementEditResult.Done) {
                    AnnouncementEditOutcome.Deleted
                } else {
                    AnnouncementEditOutcome.AlreadyRemoved
                }
                _announcementEditState.value = AnnouncementEditState.Idle
                _announcementEditDone.tryEmit(AnnouncementEditDone(id, outcome))
            }
        }
    }

    /** Roster load outcome – distinguishes a genuine empty list from a load failure. */
    sealed interface MembersState {
        data object Loading : MembersState
        data class Loaded(val members: List<CourseMember>) : MembersState
        data object Error : MembersState
    }

    private val _members = MutableStateFlow<MembersState>(MembersState.Loading)
    private var membersJob: Job? = null
    val members: StateFlow<MembersState> = _members.asStateFlow()

    /** Loads the participant roster for [courseId]; a failure becomes [MembersState.Error]. */
    fun loadMembers(courseId: String) {
        membersJob?.cancel()
        _members.value = MembersState.Loading
        membersJob = viewModelScope.launch {
            _members.value = suspendCatching { MembersState.Loaded(courseRepository.courseMembers(courseId)) }
                .getOrDefault(MembersState.Error)
        }
    }

    /** Upcoming sessions of a course (CourseDetail Ablaufplan card). */
    fun courseEvents(courseId: String) = eventRepository.getEventsForCourse(courseId, orgId)

    /**
     * Lecturers of the course the detail screen shows, tagged with that course:
     * a list that survived a course switch would make "contact lecturer" on the
     * next course address the previous course's lecturer.
     */
    data class CourseLecturers(val courseId: String, val lecturers: List<Lecturer>)

    private val _lecturers = MutableStateFlow<CourseLecturers?>(null)
    val lecturers: StateFlow<CourseLecturers?> = _lecturers.asStateFlow()

    /**
     * CourseDetail course resolution independent of the selected semester – a
     * Home pinned card or cross-tab push may target a course outside the list
     * currently shown. Pending until the id lookup returns, so the screen can
     * tell "still resolving" from a genuine not-found.
     */
    sealed interface DetailCourse {
        data object Pending : DetailCourse
        data class Resolved(val course: Course?) : DetailCourse
    }

    private val _detailCourse = MutableStateFlow<DetailCourse>(DetailCourse.Pending)
    val detailCourse: StateFlow<DetailCourse> = _detailCourse.asStateFlow()

    // Loads for the previous course; cancelled so a late answer cannot land on the next one.
    private var extrasJobs: List<Job> = emptyList()

    /** Loads the CourseDetail side-data: course fallback + events + news + lecturers. */
    fun loadCourseExtras(courseId: String) {
        extrasJobs.forEach { it.cancel() }
        _detailCourse.value = DetailCourse.Pending
        _lecturers.value = CourseLecturers(courseId, emptyList())
        extrasJobs = listOf(
            viewModelScope.launch {
                _detailCourse.value = DetailCourse.Resolved(
                    suspendCatching { courseRepository.getCourseById(courseId, orgId) }.getOrNull(),
                )
            },
            viewModelScope.launch { suspendCatching { eventRepository.syncCourseEvents(courseId, orgId) } },
            viewModelScope.launch {
                suspendCatching { announcementRepository.syncCourseAnnouncements(courseId, orgId) }
            },
            viewModelScope.launch {
                val loaded = suspendCatching { courseRepository.courseLecturers(courseId) }.getOrDefault(emptyList())
                _lecturers.value = CourseLecturers(courseId, loaded)
                // The server answers: ask once more for what an offline start could not learn.
                if (loaded.isNotEmpty() && !teachingAnswered) {
                    teachingAnswered = true
                    loadTeaching()
                }
            },
        )
    }

    /** Whether the taught courses were asked for while the server was known to answer. */
    private var teachingAnswered = false

    /** Course ids where the user teaches. */
    private val teachingState = MutableStateFlow<Set<String>>(emptySet())
    val teachingCourseIds: StateFlow<Set<String>> = teachingState

    /** Pinned course ids for the lecturer quick-access . */
    val pinnedCourseIds: StateFlow<List<String>> = appPreferences.pinnedCourseIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { loadTeaching() }
    }

    /** Reads the taught courses. A failed read comes back empty and never takes away known ones. */
    private suspend fun loadTeaching() {
        val teaching = suspendCatching { courseRepository.teachingCourseIds(orgId) }.getOrDefault(emptySet())
        if (teaching.isEmpty()) return
        teachingAnswered = true
        teachingState.value = teaching
    }

    fun isTeaching(courseId: String): Boolean = courseId in teachingState.value

    /**
     * Pins or unpins a course. Reads the stored list rather than [pinnedCourseIds]:
     * that flow starts empty until DataStore emits, and writing on top of the
     * placeholder would drop every existing pin.
     */
    /**
     * The arrangement one course's page follows: its own if it has one, else
     * the one every course follows, reconciled with the cards this build
     * knows.
     */
    fun courseCards(courseId: String): Flow<List<CourseCardSetting>> =
        combine(
            appPreferences.courseCards(courseId),
            appPreferences.defaultCourseCards,
        ) { own, shared ->
            own.ifEmpty { shared }.mergedWithCardDefaults()
        }

    /** Whether this course deviates from the arrangement of the others. */
    fun hasOwnCourseCards(courseId: String): Flow<Boolean> =
        appPreferences.courseCards(courseId).map { it.isNotEmpty() }

    /** Keeps [cards] as this course's own arrangement. */
    fun saveCourseCards(courseId: String, cards: List<CourseCardSetting>) {
        viewModelScope.launchWrite { appPreferences.setCourseCards(courseId, cards) }
    }

    /** Makes [cards] the arrangement of every course and drops the deviations. */
    fun applyCourseCardsToAll(cards: List<CourseCardSetting>) {
        viewModelScope.launchWrite { appPreferences.setDefaultCourseCards(cards) }
    }

    /** Lets this course follow the arrangement of the others again. */
    fun resetCourseCards(courseId: String) {
        viewModelScope.launchWrite { appPreferences.resetCourseCards(courseId) }
    }

    /** Back to the app's own arrangement, for every course. */
    fun resetAllCourseCards() {
        viewModelScope.launchWrite { appPreferences.resetAllCourseCards() }
    }

    fun togglePin(courseId: String) {
        viewModelScope.launchWrite {
            val current = appPreferences.pinnedCourseIds.first()
            appPreferences.setPinnedCourseIds(if (courseId in current) current - courseId else current + courseId)
        }
    }

    /** Gives the course a colour from the scheme's tones on this device only. */
    fun setCourseColor(courseId: String, group: Int) {
        viewModelScope.launch {
            suspendCatching { courseRepository.setCourseColor(courseId, orgId, group) }
            // A course outside the listed semester is shown from the id lookup.
            val lookup = _detailCourse.value
            if (lookup is DetailCourse.Resolved && lookup.course?.id == courseId) {
                _detailCourse.value = DetailCourse.Resolved(lookup.course.copy(colorGroup = group, colorChosen = true))
            }
        }
    }

    /** Course-scoped announcements for the CourseDetail news card. */
    fun courseAnnouncements(courseId: String) = announcementRepository.getAnnouncementsForCourse(courseId, orgId)

    /** Visible semesters for the org (for the picker). */
    val semesters: StateFlow<List<Semester>> =
        semesterRepository.getVisibleSemesters(orgId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** User override; null = follow the default semester. */
    private val overrideSemesterIdState = MutableStateFlow<String?>(null)

    /** The semester currently displayed – user override or the current semester. */
    val selectedSemester: StateFlow<Semester?> = combine(
        semesters,
        overrideSemesterIdState,
    ) { sems, override ->
        sems.find { it.id == override }
            // Enrolment list is backward-looking: show the current semester, never
            // jump ahead to a not-yet-started one (use defaultSemester only for the
            // forward-looking catalogue/files/schedule pickers).
            ?: SemesterSelector.currentSemester(sems, System.currentTimeMillis() / 1000)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Bumped to read the store again after it failed. */
    private val retries = MutableStateFlow(0)

    val uiState: StateFlow<CoursesUiState> = combine(selectedSemester, retries) { semester, _ -> semester }
        .flatMapLatest { sem ->
            val semId = sem?.id ?: ""
            courseRepository.getCoursesForSemester(semId, orgId)
                .map<List<Course>, CoursesUiState> { CoursesUiState.Loaded(it) }
                .catch { emit(CoursesUiState.Error) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoursesUiState.Loading)

    private val lecturerSearch = CourseLecturerSearch(viewModelScope, courseRepository::courseLecturerNames)

    /** Lecturer names the course search knows so far. */
    val lecturerNames: StateFlow<CourseLecturerNames> = lecturerSearch.state

    /** Lets the course search find the lecturers of [courses] as well. */
    fun searchLecturers(query: String, courses: List<Course>) = lecturerSearch.search(query, courses.map { it.id })

    /** Switch semester – sets the override and fetches that semester's courses. */
    fun switchSemester(semesterId: String) {
        overrideSemesterIdState.value = semesterId
        viewModelScope.launch {
            suspendCatching { courseRepository.syncCoursesForSemester(semesterId, orgId) }
        }
    }

    private val _refreshing = MutableStateFlow(false)

    /** True while a refresh of the course list runs. */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val refreshFailures = Channel<Unit>(Channel.CONFLATED)

    /** One signal per refresh of the course list that failed. */
    val refreshFailed: Flow<Unit> = refreshFailures.receiveAsFlow()

    fun refresh() {
        if (uiState.value is CoursesUiState.Error) retries.update { it + 1 }
        viewModelScope.launch { loadTeaching() }
        viewModelScope.launch {
            _refreshing.value = true
            val semId = selectedSemester.value?.id ?: ""
            val result = suspendCatching { courseRepository.syncCoursesForSemester(semId, orgId) }
            _refreshing.value = false
            if (result.isFailure) refreshFailures.send(Unit)
        }
    }

    private val _detailRefreshing = MutableStateFlow(false)
    val detailRefreshing: StateFlow<Boolean> = _detailRefreshing.asStateFlow()

    /** Pull-to-refresh for the course-detail screen: course metadata + its news. */
    fun refreshCourseDetail() {
        viewModelScope.launch { loadTeaching() }
        viewModelScope.launch {
            _detailRefreshing.value = true
            val semId = selectedSemester.value?.id ?: ""
            suspendCatching { courseRepository.syncCoursesForSemester(semId, orgId) }
            suspendCatching { announcementRepository.syncAnnouncements(orgId) }
            _detailRefreshing.value = false
        }
    }
}

/** The lecturers of [courseId], or none while only another course's list is known. */
internal fun CoursesViewModel.CourseLecturers?.forCourse(courseId: String): List<Lecturer> =
    this?.takeIf { it.courseId == courseId }?.lecturers.orEmpty()
