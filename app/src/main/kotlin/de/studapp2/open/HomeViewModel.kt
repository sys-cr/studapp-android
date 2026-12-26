// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseSections
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.MensaProvider
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.enabledMensaProvider
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.repository.ListWindow
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Aggregated home-cover state – the top items for each widget. */
data class HomeUiState(
    val upcomingEvents: List<Event> = emptyList(),
    val topAnnouncements: List<Announcement> = emptyList(),
    /** Every stored course: the current one is looked up by the next session. */
    val courses: List<Course> = emptyList(),
    val topMessages: List<Message> = emptyList(),
    val recentFiles: List<FileRef> = emptyList(),
    /** True while the first files are fetched; the empty tile then says so. */
    val loadingFiles: Boolean = false,
    // Total unread counts across the whole org/inbox – drive the widget
    // header overflow badges (shown only when more unread than the 3 rows).
    val totalUnreadAnnouncements: Int = 0,
    val totalUnreadMessages: Int = 0,
    /** Course id → Stud.IP colour group, for the course tone beside each session. */
    val courseColorGroups: Map<String, Int?> = emptyMap(),
)

/**
 * Aggregates the home-cover widgets from the local Room cache. Renders
 * immediately from cache; the bootstrap sync fills it in transparently.
 */
class HomeViewModel(
    private val orgId: String,
    private val eventRepository: EventRepository,
    private val announcementRepository: AnnouncementRepository,
    private val courseRepository: CourseRepository,
    semesterRepository: SemesterRepository,
    private val appPreferences: AppPreferences,
    private val messageRepository: MessageRepository,
    fileRepository: FileRepository,
    private val userRepository: UserRepository,
    private val organizationRepository: OrganizationRepository,
) : ViewModel() {

    // Bumped on refresh; every (re)subscription also recomputes "now", so the
    // upcoming-events window never freezes at construction time.
    private val reloadTick = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val upcomingEvents: Flow<List<Event>> = reloadTick.flatMapLatest {
        val now = System.currentTimeMillis() / 1000
        eventRepository.getEventsInRange(now, now + UPCOMING_WINDOW_SECONDS, orgId)
    }

    private val mensaProviderState = MutableStateFlow<MensaProvider?>(null)

    /**
     * Mensa descriptor of the current organisation, null until resolved, when
     * absent, or when the registry does not enable the `mensa` feature.
     */
    val mensaProvider: StateFlow<MensaProvider?> = mensaProviderState.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    // Logged-in user id, resolved on each message sync. Lets the "Recent
    // messages" widget show only RECEIVED unread messages (senderId != me),
    // mirroring iOS – the message store also holds own-sent (outbox) rows,
    // which must not count as unread for the user.
    private val currentUserIdState = MutableStateFlow<String?>(null)

    private val profileState = MutableStateFlow<UserProfile?>(null)

    /** The signed-in user – name initials and picture for the header. */
    val profile: StateFlow<UserProfile?> = profileState.asStateFlow()

    /** Current set of pinned course ids – drives the editor's toggle state. */
    val pinnedIds: StateFlow<Set<String>> = appPreferences.pinnedCourseIds
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /**
     * Pinned courses resolved from the cache, in pin order. A pin whose course is
     * no longer cached is skipped here but never removed: a pin stays until the
     * user unpins it.
     */
    private val pinnedCachedCourses: Flow<List<Course>> = combine(
        courseRepository.getAllCourses(orgId),
        appPreferences.pinnedCourseIds,
    ) { courses, pinnedIds ->
        val byId = courses.associateBy { it.id }
        pinnedIds.mapNotNull { id -> byId[id] }
    }

    /** Pinned courses for the lecturer quick-access strip , resolved from the cache. */
    val pinnedCourses: StateFlow<List<Course>> = pinnedCachedCourses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Courses of the semester Stud.IP flags `is-current`; the app does not guess
     * one, so without it the list is empty.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val currentSemesterCourses: Flow<List<Course>> = semesterRepository.getVisibleSemesters(orgId)
        .map { semesters -> semesters.firstOrNull { it.isCurrent }?.id }
        .distinctUntilChanged()
        .flatMapLatest { semesterId ->
            if (semesterId == null) {
                flowOf(emptyList())
            } else {
                courseRepository.getCoursesForSemester(semesterId, orgId)
            }
        }

    private val firstFiles = FirstFilesSync(orgId, fileRepository, appPreferences, currentSemesterCourses)

    /**
     * Candidate list for the pin editor: the courses of the current semester
     * plus every study group, plus any still-pinned course from another
     * semester so it can be unpinned there. Independent of the semester browsed
     * in the Courses tab – the membership read keeps a course filed under each
     * semester that lists it.
     *
     * Without a current semester the editor offers study groups and pins only.
     */
    val pinCandidates: StateFlow<CourseSections> = combine(
        currentSemesterCourses,
        courseRepository.getStudyGroups(orgId),
        pinnedCachedCourses,
        ::pinCandidateSections,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CourseSections(emptyList(), emptyList()))

    /** The newest unread entries of a store, and how many there are in all. */
    private data class Unread<T>(val newest: List<T>, val total: Int)

    private val unreadAnnouncements: Flow<Unread<Announcement>> = combine(
        announcementRepository.getUnreadAnnouncements(orgId, ListWindow.HOME),
        announcementRepository.getUnreadAnnouncementCount(orgId),
    ) { announcements, count -> Unread(announcements, count) }

    // RECEIVED messages only, mirroring iOS. Sent messages are stored read, so
    // they never reach the unread queries; the sender check only drops a message
    // the user sent to themselves, for which the query asks one spare row.
    private val unreadMessages: Flow<Unread<Message>> = combine(
        messageRepository.getUnread(orgId, ListWindow.HOME + 1),
        messageRepository.getUnreadCount(orgId),
        currentUserIdState,
    ) { messages, count, me -> Unread(messages.filter { it.senderId != me }.take(ListWindow.HOME), count) }

    /** Home surfaces what needs attention: unread announcements and messages, newest first. */
    val uiState: StateFlow<HomeUiState> = combine(
        upcomingEvents,
        unreadAnnouncements,
        unreadMessages,
        courseRepository.getAllCourses(orgId),
        fileRepository.getRecentFiles(orgId, ListWindow.HOME),
    ) { events, announcements, messages, courses, files ->
        HomeUiState(
            upcomingEvents = events.take(ListWindow.HOME),
            topAnnouncements = announcements.newest,
            courses = courses,
            topMessages = messages.newest,
            recentFiles = files,
            totalUnreadAnnouncements = announcements.total,
            totalUnreadMessages = messages.total,
            courseColorGroups = courses.associate { it.id to it.colorGroup },
        )
    }.combine(firstFiles.running) { state, loading -> state.copy(loadingFiles = loading) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Course ids the current user teaches – drives the lecturer quick-action strip. */
    private val teachingState = MutableStateFlow<Set<String>>(emptySet())
    val teachingCourseIds: StateFlow<Set<String>> = teachingState.asStateFlow()

    private var identityJob: Job? = null

    init {
        // The widgets' data (events, announcements, messages, courses) is pulled
        // by the cold-start bootstrap and read back through the Room flows above –
        // syncing it again from this view model just doubled every request. Only
        // the identity and the first files, which the bootstrap leaves out, are
        // fetched here.
        viewModelScope.launch { firstFiles.run() }
        loadIdentity()
        viewModelScope.launch {
            // Registry gate: without the `mensa` feature no tile, so no request to OpenMensa.
            mensaProviderState.value = suspendCatching { organizationRepository.getOrganizationById(orgId) }
                .getOrNull()?.enabledMensaProvider
        }
    }

    /** Who is signed in and what they teach. A failed read never takes away what is known. */
    private fun loadIdentity() {
        if (identityJob?.isActive == true) return
        identityJob = viewModelScope.launch {
            launch {
                suspendCatching { userRepository.fetchProfile(orgId) }.getOrNull()?.let {
                    currentUserIdState.value = it.id
                    profileState.value = it
                }
            }
            launch {
                suspendCatching { courseRepository.teachingCourseIds(orgId) }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { teachingState.value = it }
            }
        }
    }

    /** Reads the identity again while it is unknown, e.g. after an offline start. */
    fun loadIdentityIfMissing() {
        if (profileState.value == null) loadIdentity()
    }

    /** Pins a course (keeps insertion order, de-duplicates). */
    fun pin(courseId: String) = changePins { ids -> if (courseId in ids) ids else ids + courseId }

    /** Removes a pinned course (lecturer quick-access edit mode). */
    fun unpin(courseId: String) = changePins { ids -> ids - courseId }

    /** One change after the other: each starts from the list the one before it stored. */
    private fun changePins(change: (List<String>) -> List<String>) {
        viewModelScope.launch {
            suspendCatching {
                pinChanges.withLock {
                    val ids = appPreferences.pinnedCourseIds.first()
                    appPreferences.setPinnedCourseIds(change(ids))
                }
            }
        }
    }

    private val pinChanges = Mutex()

    /** Pull-to-refresh: re-pulls events, news and the inbox, and the files while there are none. */
    fun refresh() {
        viewModelScope.launch {
            // Not waited for: a crawl over every course takes a while.
            viewModelScope.launch { firstFiles.run() }
            loadIdentity()
            _refreshing.value = true
            reloadTick.update { it + 1 }
            suspendCatching { eventRepository.syncEvents(orgId) }
            suspendCatching { announcementRepository.syncAnnouncements(orgId) }
            suspendCatching { messageRepository.syncMessages(orgId) }.getOrNull()
                ?.let { currentUserIdState.value = it }
            _refreshing.value = false
        }
    }

    private companion object {
        const val UPCOMING_WINDOW_SECONDS = 14L * 24 * 3600
    }
}

/**
 * Pin-editor sections: the regular courses of [semesterCourses] plus every study
 * group, whether the semester lists it or not (study groups are not semester-bound).
 * [pinnedCourses] outside the current semester are appended to the regular
 * section (study groups to theirs) so a pin from an earlier semester can still be
 * removed; once unpinned they drop out of the sheet again.
 */
internal fun pinCandidateSections(
    semesterCourses: List<Course>,
    studyGroups: List<Course>,
    pinnedCourses: List<Course> = emptyList(),
): CourseSections {
    val (pinnedGroups, pinnedRegular) = pinnedCourses.partition { it.isStudyGroup }
    return CourseSections(
        courses = (semesterCourses.filterNot { it.isStudyGroup } + pinnedRegular).distinctBy { it.id },
        studyGroups = (studyGroups + semesterCourses.filter { it.isStudyGroup } + pinnedGroups).distinctBy { it.id },
    )
}
