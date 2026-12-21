// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseCards
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.core.domain.Lecturer
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.splitNextSession
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppCourseColorSheet
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailScreen(
    courseId: String,
    viewModel: CoursesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    pendingAction: CourseQuickAction? = null,
    onActionConsumed: () -> Unit = {},
    onOpenFiles: (courseId: String, courseTitle: String) -> Unit = { _, _ -> },
    onContactLecturer: ((Lecturer) -> Unit)? = null,
    onMessageMember: ((CourseMember) -> Unit)? = null,
    onOpenInStudIp: () -> Unit = {},
    /** Whether this site offers the chat at all; without it the card is not part of the arrangement. */
    hasBlubber: Boolean = false,
    blubberCard: @Composable (courseId: String) -> Unit = {},
    forumCard: @Composable (courseId: String) -> Unit = {},
    coursewareCard: @Composable (courseId: String) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Semester-list hit first, then the id lookup: a Home pinned card or
    // cross-tab push may target a course outside the selected semester.
    val detailLookup by viewModel.detailCourse.collectAsStateWithLifecycle()
    val course = (state as? CoursesUiState.Loaded)?.courses?.find { it.id == courseId }
        ?: (detailLookup as? CoursesViewModel.DetailCourse.Resolved)?.course
    val semesters by viewModel.semesters.collectAsStateWithLifecycle()
    val announcements by viewModel.courseAnnouncements(courseId)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val events by viewModel.courseEvents(courseId).collectAsStateWithLifecycle(emptyList())
    val lecturers = viewModel.lecturers.collectAsStateWithLifecycle().value.forCourse(courseId)
    LaunchedEffect(courseId) {
        viewModel.loadCourseExtras(courseId)
    }
    val refreshing by viewModel.detailRefreshing.collectAsStateWithLifecycle()
    val pinned by viewModel.pinnedCourseIds.collectAsStateWithLifecycle()
    val teaching by viewModel.teachingCourseIds.collectAsStateWithLifecycle()
    val isPinned = courseId in pinned
    val isTeaching = courseId in teaching
    // The open announcement is kept as an id so it survives recreation; the
    // record itself is resolved from the loaded list.
    var openAnnouncementId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingAnnouncementId by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = CourseAnnouncementSurface(
        nav = AnnouncementNav(
            openId = openAnnouncementId,
            editingId = editingAnnouncementId,
            onOpen = { openAnnouncementId = it },
            onEdit = { editingAnnouncementId = it },
        ),
        announcements = announcements,
        viewModel = viewModel,
        modifier = modifier,
    )
    if (shown) return
    var composerMode by rememberSaveable { mutableStateOf<CoursesViewModel.ComposerMode?>(null) }
    var page by rememberSaveable { mutableStateOf<CoursePageKind?>(null) }
    var showColorSheet by rememberSaveable { mutableStateOf(false) }
    var showCardsSheet by rememberSaveable { mutableStateOf(false) }
    val members by viewModel.members.collectAsStateWithLifecycle()
    // Lecturers see how many take part; the roster load serves the count.
    LaunchedEffect(courseId, isTeaching) { if (isTeaching) viewModel.loadMembers(courseId) }
    // A quick-action arriving from a Home pinned card auto-opens the matching
    // surface. Upload routes to the course's files.
    LaunchedEffect(courseId, pendingAction) {
        applyPendingAction(
            pendingAction = pendingAction,
            targets = PendingActionTargets(
                onShowMembers = { page = CoursePageKind.Members },
                onComposer = { composerMode = it },
                onOpenFiles = { course?.let { onOpenFiles(it.id, it.displayTitle) } },
            ),
        )
        if (pendingAction != null) onActionConsumed()
    }
    composerMode?.let { mode ->
        BackHandler { composerMode = null }
        LecturerComposer(
            viewModel = viewModel,
            courseId = courseId,
            mode = mode,
            onClose = { composerMode = null },
            modifier = modifier,
        )
        return
    }
    page?.let { current ->
        BackHandler { page = null }
        CourseSubPage(
            page = current,
            course = course,
            events = events,
            lecturers = lecturers,
            announcements = announcements,
            isTeaching = isTeaching,
            viewModel = viewModel,
            actions = CourseSubPageActions(
                onBack = { page = null },
                onOpenAnnouncement = { openAnnouncementId = it.id },
                onWriteAnnouncement = { composerMode = CoursesViewModel.ComposerMode.Announcement },
                onMessageAll = {
                    page = null
                    composerMode = CoursesViewModel.ComposerMode.MassMail
                },
                onContactLecturer = onContactLecturer,
                onMessageMember = onMessageMember,
            ),
            modifier = modifier,
        )
        return
    }

    val nextPlaces = rememberNextSessionPlaces(events, viewModel)
    val cards by viewModel.courseCards(courseId).collectAsStateWithLifecycle(CourseCards.DEFAULT)
    val hasOwnCards by viewModel.hasOwnCourseCards(courseId).collectAsStateWithLifecycle(false)
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            CourseDetailNavStrip(
                isTeaching = isTeaching,
                isPinned = isPinned,
                onBack = onBack,
                onTogglePin = { viewModel.togglePin(courseId) },
                onChangeColor = { showColorSheet = true },
                onArrangeCards = { showCardsSheet = true },
                onMassMail = { composerMode = CoursesViewModel.ComposerMode.MassMail },
                onAnnounce = { composerMode = CoursesViewModel.ComposerMode.Announcement },
            )
            CourseDetailBody(
                listState = state,
                lookupPending = detailLookup is CoursesViewModel.DetailCourse.Pending,
                course = course,
                refreshing = refreshing,
                onRefresh = viewModel::refreshCourseDetail,
                onRetry = viewModel::refresh,
            ) { resolved ->
                CourseDetailContent(
                    data = CourseDetailData(
                        course = resolved,
                        upcoming = upcomingSessions(events),
                        semesterLabel = resolveSemesterLabel(resolved, semesters),
                        lecturerNames = lecturers.filter { it.permission == "dozent" }.map { it.name },
                        lecturerCount = lecturers.size,
                        announcementCount = announcements.size,
                        participantCount = (members as? CoursesViewModel.MembersState.Loaded)?.members?.size,
                        isLecturer = isTeaching,
                        nextSessionPlaces = nextPlaces,
                        hasBlubber = hasBlubber,
                    ),
                    cards = cards,
                    navigation = CourseDetailNavigation(
                        onOpenDescription = { page = CoursePageKind.Description },
                        onOpenSchedulePlan = { page = CoursePageKind.Plan },
                        onOpenLecturers = { page = CoursePageKind.Lecturers },
                        onOpenParticipants = { page = CoursePageKind.Members },
                        onOpenFiles = { onOpenFiles(resolved.id, resolved.displayTitle) },
                        onOpenAnnouncements = { page = CoursePageKind.Announcements },
                        onOpenInStudIp = onOpenInStudIp,
                    ),
                    blubberCard = { blubberCard(courseId) },
                    forumCard = { forumCard(courseId) },
                    coursewareCard = { coursewareCard(courseId) },
                )
            }
        }
    }
    if (showCardsSheet) {
        CourseCardsSheet(
            cards = cards,
            catalog = cardCatalogOf(course, announcements.size, isTeaching, hasBlubber),
            hasOwnArrangement = hasOwnCards,
            onPersist = { viewModel.saveCourseCards(courseId, it) },
            onApplyToAll = { viewModel.applyCourseCardsToAll(it) },
            onResetCourse = { viewModel.resetCourseCards(courseId) },
            onResetAll = { viewModel.resetAllCourseCards() },
            onDismiss = { showCardsSheet = false },
        )
    }
    if (showColorSheet) {
        CourseColorSheetHost(course, viewModel, onDismiss = { showColorSheet = false })
    }
}

@Composable
private fun CourseColorSheetHost(course: Course?, viewModel: CoursesViewModel, onDismiss: () -> Unit) {
    course ?: return
    StudAppCourseColorSheet(
        courseTitle = course.displayTitle,
        selected = course.colorGroup,
        onSelect = { viewModel.setCourseColor(course.id, it) },
        onDismiss = onDismiss,
    )
}

/** Pages reached from the course. */
private enum class CoursePageKind { Description, Plan, Lecturers, Members, Announcements }

/** Callbacks of the course's pages. */
private data class CourseSubPageActions(
    val onBack: () -> Unit,
    val onOpenAnnouncement: (Announcement) -> Unit,
    val onWriteAnnouncement: () -> Unit,
    val onMessageAll: () -> Unit,
    val onContactLecturer: ((Lecturer) -> Unit)?,
    val onMessageMember: ((CourseMember) -> Unit)?,
)

@Composable
private fun CourseSubPage(
    page: CoursePageKind,
    course: Course?,
    events: List<Event>,
    lecturers: List<Lecturer>,
    announcements: List<Announcement>,
    isTeaching: Boolean,
    viewModel: CoursesViewModel,
    actions: CourseSubPageActions,
    modifier: Modifier,
) {
    val colors = studAppColors()
    when (page) {
        CoursePageKind.Description -> CourseDescriptionScreen(
            title = course?.displayTitle.orEmpty(),
            description = course?.description.orEmpty(),
            onBack = actions.onBack,
            modifier = modifier,
        )
        CoursePageKind.Plan -> CourseSchedulePlanScreen(
            events = events,
            tone = course?.let { colors.colorForCourse(it.colorGroup, it.id) } ?: colors.accent,
            onBack = actions.onBack,
            modifier = modifier,
        )
        CoursePageKind.Lecturers -> CourseLecturersScreen(
            lecturers = lecturers,
            onContactLecturer = actions.onContactLecturer,
            onBack = actions.onBack,
            modifier = modifier,
        )
        CoursePageKind.Members -> ParticipantListScreen(
            viewModel = viewModel,
            courseId = course?.id.orEmpty(),
            onBack = actions.onBack,
            onMessageMember = actions.onMessageMember,
            // In-roster "message all" opens the mass-mail composer.
            onMessageAll = actions.onMessageAll,
            // Addresses of other participants only for those who teach the course.
            includeEmails = isTeaching,
            modifier = modifier,
        )
        CoursePageKind.Announcements -> CourseAnnouncementsScreen(
            announcements = announcements,
            onOpen = actions.onOpenAnnouncement,
            onBack = actions.onBack,
            modifier = modifier,
            onWrite = actions.onWriteAnnouncement.takeIf { isTeaching },
        )
    }
}

/** Which announcement is open or being edited, and how to change that. */
private data class AnnouncementNav(
    val openId: String?,
    val editingId: String?,
    val onOpen: (String?) -> Unit,
    val onEdit: (String?) -> Unit,
)

/**
 * The editor or the detail of one course announcement, when one is open.
 * Returns whether it drew anything, so the caller can skip the course page.
 *
 * Both keep the last record they resolved: once an announcement is deleted
 * or found gone, the detail must stay long enough to confirm that, and the
 * editor must keep the lecturer's text instead of vanishing with the row.
 */
@Composable
private fun CourseAnnouncementSurface(
    nav: AnnouncementNav,
    announcements: List<Announcement>,
    viewModel: CoursesViewModel,
    modifier: Modifier,
): Boolean {
    val editing = rememberLastKnown(nav.editingId) { id -> announcements.firstOrNull { it.id == id } }
    val open = rememberLastKnown(nav.openId) { id -> announcements.firstOrNull { it.id == id } }
    if (editing != null) {
        BackHandler { nav.onEdit(null) }
        AnnouncementEditor(viewModel, editing, onClose = { nav.onEdit(null) }, modifier = modifier)
        return true
    }
    if (open == null) return false
    BackHandler { nav.onOpen(null) }
    CourseAnnouncementDetail(
        announcement = open,
        onBack = { nav.onOpen(null) },
        modifier = modifier,
        actions = {
            AnnouncementLecturerMenu(
                viewModel = viewModel,
                announcement = open,
                onEdit = { nav.onEdit(open.id) },
                onDeleted = { nav.onOpen(null) },
            )
        },
    )
    return true
}

/** The record [resolve] finds for [key], or the last one it found while [key] stays. */
@Composable
private fun <T : Any> rememberLastKnown(key: String?, resolve: (String) -> T?): T? {
    val last = remember(key) { LastKnown<T>() }
    if (key == null) return null
    resolve(key)?.let { last.value = it }
    return last.value
}

/** Plain holder: remembering a value is not a state change that should recompose. */
private class LastKnown<T : Any> {
    var value: T? = null
}

/** Rooms of the next session; only it asks the site, never the list rows. */
@Composable
private fun rememberNextSessionPlaces(events: List<Event>, viewModel: CoursesViewModel): List<EventPlace> {
    val next = upcomingSessions(events).splitNextSession().first
    val places by produceState(emptyList<EventPlace>(), next?.id) {
        value = next?.let { viewModel.places(it) }.orEmpty()
    }
    return places
}

/** The next three sessions that have not ended. */
private fun upcomingSessions(events: List<Event>): List<Event> {
    val now = System.currentTimeMillis() / 1000
    return events.filter { it.end >= now }.sortedBy { it.start }.take(UPCOMING_SESSIONS)
}

private const val UPCOMING_SESSIONS = 3

/** Resolves the human-readable semester title for the course, or null. */
private fun resolveSemesterLabel(
    course: Course?,
    semesters: List<Semester>,
): String? = course?.semesterId?.let { id -> semesters.find { it.id == id }?.title }

/** Surfaces a pending quick-action can route to. */
private data class PendingActionTargets(
    val onShowMembers: () -> Unit,
    val onComposer: (CoursesViewModel.ComposerMode) -> Unit,
    val onOpenFiles: () -> Unit,
)

/** Quick-action dispatcher for a pending action arriving from a Home pinned card. */
private fun applyPendingAction(
    pendingAction: CourseQuickAction?,
    targets: PendingActionTargets,
) {
    when (pendingAction) {
        CourseQuickAction.Participants -> targets.onShowMembers()
        CourseQuickAction.MassMail -> targets.onComposer(CoursesViewModel.ComposerMode.MassMail)
        CourseQuickAction.Announce -> targets.onComposer(CoursesViewModel.ComposerMode.Announcement)
        CourseQuickAction.Upload -> targets.onOpenFiles()
        null -> Unit
    }
}

/**
 * Course-detail body. Resolves the four cases the way iOS does: a still-loading
 * course list shows the loader, a list error shows an error+retry, a loaded list
 * that lacks this course shows the not-found empty state, and a resolved course
 * shows the refreshable [content].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CourseDetailBody(
    listState: CoursesUiState,
    lookupPending: Boolean,
    course: Course?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    content: @Composable (Course) -> Unit,
) {
    if (course == null) {
        when {
            listState is CoursesUiState.Error -> StudAppErrorState(
                title = stringResource(R.string.course_detail_error_title),
                message = stringResource(R.string.courses_error_message),
                retryLabel = stringResource(R.string.courses_retry),
                onRetry = onRetry,
            )
            // Not-found only once BOTH sources came back empty; while the
            // id lookup is still pending this is a loading state, not a miss.
            listState is CoursesUiState.Loaded && !lookupPending -> StudAppEmptyState(
                icon = Icons.AutoMirrored.Filled.MenuBook,
                title = stringResource(R.string.course_detail_notfound_title),
                description = stringResource(R.string.course_detail_notfound_desc),
            )
            else -> LoadingView()
        }
        return
    }
    PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        content(course)
    }
}

/** Detail nav strip – back button and the course menu (pin, colour, lecturer writing). */
@Composable
private fun CourseDetailNavStrip(
    isTeaching: Boolean,
    isPinned: Boolean,
    onBack: () -> Unit,
    onTogglePin: () -> Unit,
    onChangeColor: () -> Unit,
    onArrangeCards: () -> Unit,
    onMassMail: () -> Unit,
    onAnnounce: () -> Unit,
) {
    val colors = studAppColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = Spacing.s, end = Spacing.l, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.course_back),
                tint = colors.onBackground,
            )
        }
        Spacer(Modifier.weight(1f))
        StudAppHeaderActionMenu(
            contentDescription = stringResource(R.string.course_menu),
            modifier = Modifier.testTag("course.detail.menu"),
        ) { dismiss ->
            fun item(action: () -> Unit): () -> Unit = {
                dismiss()
                action()
            }
            StudAppMenuItem(
                icon = if (isPinned) Icons.Outlined.PushPin else Icons.Default.PushPin,
                text = stringResource(if (isPinned) R.string.course_unpin else R.string.course_pin),
                onClick = item(onTogglePin),
            )
            StudAppMenuItem(
                icon = Icons.Default.Palette,
                text = stringResource(R.string.course_color_menu),
                onClick = item(onChangeColor),
            )
            StudAppMenuItem(
                icon = Icons.Default.Dashboard,
                text = stringResource(R.string.course_cards_menu),
                onClick = item(onArrangeCards),
            )
            // Lecturer writing, shown by role; the server stays the authority.
            if (isTeaching) {
                StudAppMenuItem(
                    icon = Icons.AutoMirrored.Filled.Send,
                    text = stringResource(R.string.course_write_massmail),
                    onClick = item(onMassMail),
                )
                StudAppMenuItem(
                    icon = Icons.Default.Campaign,
                    text = stringResource(R.string.course_write_announcement),
                    onClick = item(onAnnounce),
                )
            }
        }
    }
}
