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

/** Aggregated home-cover state – the top items for each widget. */
data class HomeUiState(
    val upcomingEvents: List<Event> = emptyList(),
    val topAnnouncements: List<Announcement> = emptyList(),
    val courses: List<Course> = emptyList(),
    val topMessages: List<Message> = emptyList(),
    val recentFiles: List<FileRef> = emptyList(),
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
    courseRepository: CourseRepository,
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
     * Candidate list for the pin editor: the courses of the current semester
     * plus every study group, plus any still-pinned course from another
     * semester so it can be unpinned there. Independent of the semester browsed
     * in the Courses tab – the membership read keeps a course filed under each
     * semester that lists it.
     *
     * The current semester is the one Stud.IP flags `is-current`; the app does
     * not guess one. Without it the editor offers study groups and pins only.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pinCandidates: StateFlow<CourseSections> = combine(
        semesterRepository.getVisibleSemesters(orgId)
            .map { semesters -> semesters.firstOrNull { it.isCurrent }?.id }
            .distinctUntilChanged()
            .flatMapLatest { semesterId ->
                if (semesterId == null) {
                    flowOf(emptyList())
                } else {
                    courseRepository.getCoursesForSemester(semesterId, orgId)
                }
            },
        courseRepository.getStudyGroups(orgId),
        pinnedCachedCourses,
        ::pinCandidateSections,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CourseSections(emptyList(), emptyList()))

    val uiState: StateFlow<HomeUiState> = combine(
        upcomingEvents,
        announcementRepository.getUnreadAnnouncements(orgId, ListWindow.HOME),
        announcementRepository.getUnreadAnnouncementCount(orgId),
        courseRepository.getAllCourses(orgId),
        // One spare row, so a message the user sent to themselves can be skipped.
        messageRepository.getUnread(orgId, ListWindow.HOME + 1),
        messageRepository.getUnreadCount(orgId),
        fileRepository.getRecentFiles(orgId, ListWindow.HOME),
        currentUserIdState,
        courseRepository.getAllCourses(orgId),
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val events = values[0] as List<Event>

        @Suppress("UNCHECKED_CAST")
        val unreadAnnouncements = values[1] as List<Announcement>
        val unreadAnnouncementCount = values[2] as Int

        @Suppress("UNCHECKED_CAST")
        val courses = values[3] as List<Course>

        @Suppress("UNCHECKED_CAST")
        val unreadMessages = values[4] as List<Message>
        val unreadMessageCount = values[5] as Int

        @Suppress("UNCHECKED_CAST")
        val files = values[6] as List<FileRef>
        val me = values[7] as String?

        @Suppress("UNCHECKED_CAST")
        val allCourses = values[8] as List<Course>
        // Home surfaces what needs attention: UNREAD announcements + RECEIVED
        // unread messages only (newest first), mirroring iOS. Sent messages are
        // stored read, so they never reach the unread queries; the sender check
        // only drops a message the user sent to themselves.
        HomeUiState(
            upcomingEvents = events.take(ListWindow.HOME),
            topAnnouncements = unreadAnnouncements,
            courses = courses.take(4),
            topMessages = unreadMessages.filter { it.senderId != me }.take(ListWindow.HOME),
            recentFiles = files,
            totalUnreadAnnouncements = unreadAnnouncementCount,
            totalUnreadMessages = unreadMessageCount,
            courseColorGroups = allCourses.associate { it.id to it.colorGroup },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Course ids the current user teaches – drives the lecturer quick-action strip. */
    private val teachingState = MutableStateFlow<Set<String>>(emptySet())
    val teachingCourseIds: StateFlow<Set<String>> = teachingState.asStateFlow()

    init {
        // Only the identity is resolved here. The widgets' data (events,
        // announcements, messages, courses) is pulled by the cold-start
        // bootstrap and read back through the Room flows above – syncing it
        // again from this view model just doubled every request.
        viewModelScope.launch {
            val profile = suspendCatching { userRepository.fetchProfile(orgId) }.getOrNull()
            currentUserIdState.value = profile?.id
            profileState.value = profile
        }
        viewModelScope.launch {
            teachingState.value = suspendCatching { courseRepository.teachingCourseIds(orgId) }.getOrDefault(emptySet())
        }
        viewModelScope.launch {
            // Registry gate: without the `mensa` feature no tile, so no request to OpenMensa.
            mensaProviderState.value = suspendCatching { organizationRepository.getOrganizationById(orgId) }
                .getOrNull()?.enabledMensaProvider
        }
    }

    /** Pins a course (keeps insertion order, de-duplicates). */
    fun pin(courseId: String) {
        viewModelScope.launch {
            val ids = appPreferences.pinnedCourseIds.first()
            if (courseId !in ids) appPreferences.setPinnedCourseIds(ids + courseId)
        }
    }

    /** Removes a pinned course (lecturer quick-access edit mode). */
    fun unpin(courseId: String) {
        viewModelScope.launch {
            val ids = appPreferences.pinnedCourseIds.first()
            appPreferences.setPinnedCourseIds(ids - courseId)
        }
    }

    /** Pull-to-refresh: re-pulls events, news and the inbox (matching iOS coverage). */
    fun refresh() {
        viewModelScope.launch {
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
