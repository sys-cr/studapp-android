// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.connect.SiteUrls
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.CourseCatalogueCapability
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.core.domain.Lecturer
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.blubber.BlubberCapability
import de.studapp2.open.data.jsonapi.WebLoginTicketClient
import de.studapp2.open.feature.catalogue.CatalogueContent
import de.studapp2.open.feature.catalogue.CatalogueCourseDetailScreen
import de.studapp2.open.feature.catalogue.CatalogueViewModel
import de.studapp2.open.feature.courses.CourseDetailScreen
import de.studapp2.open.feature.courses.CourseQuickAction
import de.studapp2.open.feature.courses.CoursesViewModel
import de.studapp2.open.feature.courses.MyCoursesContent
import de.studapp2.open.feature.files.FilesViewModel
import de.studapp2.open.feature.files.FolderScreen
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSegmented
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import de.studapp2.open.feature.courses.R as CoursesR

/**
 * Minimum number of flattened string slots a saved [Course] occupies; the
 * study-group flag rides in an optional trailing slot.
 */
private const val COURSE_SAVER_FIELDS = 10

/** Keeps a browsed (not enrolled) catalogue course across recreation. */
internal val CourseSaver: Saver<Course?, Any> = listSaver<Course?, String>(
    save = { course ->
        course?.let {
            listOf(
                it.id,
                it.number.orEmpty(),
                it.title,
                it.subtitle.orEmpty(),
                it.description.orEmpty(),
                it.courseType.orEmpty(),
                it.location.orEmpty(),
                it.semesterId.orEmpty(),
                it.orgId,
                it.colorGroup?.toString().orEmpty(),
                it.isStudyGroup.toString(),
            )
        } ?: emptyList()
    },
    restore = { f ->
        if (f.size < COURSE_SAVER_FIELDS) {
            null
        } else {
            Course(
                id = f[0],
                number = f[1].ifEmpty { null },
                title = f[2],
                subtitle = f[3].ifEmpty { null },
                description = f[4].ifEmpty { null },
                courseType = f[5].ifEmpty { null },
                location = f[6].ifEmpty { null },
                semesterId = f[7].ifEmpty { null },
                orgId = f[8],
                colorGroup = f[9].toIntOrNull(),
                isStudyGroup = f.getOrNull(COURSE_SAVER_FIELDS) == true.toString(),
            )
        }
    },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoursesRoute(
    session: SessionState,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
    openCourseId: String? = null,
    onCourseConsumed: () -> Unit = {},
    openForum: ForumRequest? = null,
    onForumConsumed: () -> Unit = {},
    pendingAction: CourseQuickAction? = null,
    onActionConsumed: () -> Unit = {},
    onContactLecturer: ((Lecturer) -> Unit)? = null,
    onMessageMember: ((CourseMember) -> Unit)? = null,
    onOpenChatChannel: (courseId: String, threadId: String) -> Unit = { _, _ -> },
) {
    val vm: CoursesViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    val catalogueVm: CatalogueViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    // Course-scoped Files browser, navigated within this tab (mirrors iOS, which
    // pushes the folder tree on the Courses stack rather than switching tabs).
    val filesVm: FilesViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    val folderStack = rememberSaveable(saver = FolderStackSaver) {
        mutableStateListOf<FolderNav>()
    }
    var selectedCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    // Courseware opened from a course's card: the course and, for a course
    // with a single unit, that unit (opened directly).
    var coursewareCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    var coursewareUnitId by rememberSaveable { mutableStateOf<String?>(null) }
    var forumCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    // The home widget's request: the tab is built anew when it opens this way.
    var showsForumOverview by rememberSaveable { mutableStateOf(openForum != null) }
    var forumStart by remember { mutableStateOf(openForum?.thread) }
    LaunchedEffect(Unit) { onForumConsumed() }
    val organization = rememberOrganization(session)
    // A catalogue search/browse result opens a read-only detail in-app (not the
    // browser), since the user is not enrolled in that course.
    var catalogueCourse by rememberSaveable(stateSaver = CourseSaver) {
        mutableStateOf<Course?>(null)
    }
    // Honour a cross-tab open request (e.g. from an event's course link).
    LaunchedEffect(openCourseId) {
        if (openCourseId != null) {
            selectedCourseId = openCourseId
            onCourseConsumed()
        }
    }
    val openWebPath = rememberWebPathOpener(session, organization)
    val openInStudIp: (String) -> Unit = { courseId ->
        openWebPath("dispatch.php/course/details/index?cid=$courseId")
    }

    // Course-scoped folder browser takes precedence: a non-empty stack means the
    // user opened the Files card from a course detail.
    if (folderStack.isNotEmpty()) {
        val top = folderStack.last()
        BackHandler { folderStack.removeAt(folderStack.lastIndex) }
        FolderScreen(
            viewModel = filesVm,
            courseId = top.courseId,
            folderId = top.folderId,
            title = top.title,
            onFolderClick = { folderStack.add(FolderNav(top.courseId, it.id, it.name)) },
            onBack = { folderStack.removeAt(folderStack.lastIndex) },
            modifier = modifier,
        )
        return
    }

    coursewareCourseId?.let { courseId ->
        PageViewModelScope("courseware-$courseId") {
            CoursewareRoute(
                session = session,
                organization = organization,
                courseId = courseId,
                startUnitId = coursewareUnitId,
                onClose = {
                    coursewareCourseId = null
                    coursewareUnitId = null
                },
                onOpenChatChannel = { threadId -> onOpenChatChannel(courseId, threadId) },
                modifier = modifier,
            )
        }
        return
    }

    // Open or restored pages go with the forum when the site switches it off.
    val forumGone = isForumSwitchedOff(organization)
    forumCourseId?.takeUnless { forumGone }?.let { courseId ->
        ForumRoute(
            session = session,
            organization = organization,
            courseId = courseId,
            openWebPath = openWebPath,
            onClose = { forumCourseId = null },
            modifier = modifier,
        )
        return
    }

    val overviewHidden = forumGone.or(selectedCourseId != null)
    if (showsForumOverview && !overviewHidden) {
        ForumOverviewRoute(
            session = session,
            organization = organization,
            openWebPath = openWebPath,
            onClose = {
                showsForumOverview = false
                forumStart = null
            },
            modifier = modifier,
            start = forumStart,
        )
        return
    }

    // A site that switched the catalogue off gets neither the directory nor
    // its course pages with their hand-off to the Stud.IP enrolment.
    val catalogueAvailable = CourseCatalogueCapability.isAvailable(organization)
    val catalogueDetail = catalogueCourse?.takeIf { catalogueAvailable }
    if (catalogueDetail != null) {
        BackHandler { catalogueCourse = null }
        val isMember by catalogueVm.isMember.collectAsStateWithLifecycle()
        val catalogueSemesters by catalogueVm.semesters.collectAsStateWithLifecycle()
        // Opening the page and coming back from the browser are both moments to
        // ask whether the enrolment worked – before the background run gets to
        // it a day later.
        LifecycleResumeEffect(catalogueDetail.id) {
            catalogueVm.refreshMembership(catalogueDetail.id)
            onPauseOrDispose { }
        }
        DisposableEffect(catalogueDetail.id) {
            onDispose { catalogueVm.clearMembership() }
        }
        CatalogueCourseDetailScreen(
            course = catalogueDetail,
            onBack = { catalogueCourse = null },
            onOpenInStudIp = {
                // Noted before the browser opens: whatever the admission
                // procedure decides, from here on the background run watches
                // for the place.
                catalogueVm.follow(catalogueDetail)
                openInStudIp(catalogueDetail.id)
            },
            modifier = modifier,
            isMember = isMember,
            semesterTitle = catalogueSemesters.firstOrNull { it.id == catalogueDetail.semesterId }?.title,
        )
        return
    }

    val detailId = selectedCourseId
    if (detailId != null) {
        BackHandler { selectedCourseId = null }
        CourseDetailScreen(
            courseId = detailId,
            viewModel = vm,
            onBack = { selectedCourseId = null },
            pendingAction = pendingAction,
            onActionConsumed = onActionConsumed,
            onOpenFiles = { courseId, title -> folderStack.add(FolderNav(courseId, null, title)) },
            onContactLecturer = onContactLecturer,
            onMessageMember = onMessageMember,
            onOpenInStudIp = { openInStudIp(detailId) },
            modifier = modifier,
            // Without the chat the card is not part of the arrangement; with
            // it the card itself still decides whether this course has a
            // channel to show.
            hasBlubber = organization?.let { BlubberCapability.isEnabled(it) } == true,
            blubberCard = { courseId ->
                BlubberCourseCard(
                    session = session,
                    courseId = courseId,
                    onOpenChannel = { threadId -> onOpenChatChannel(courseId, threadId) },
                )
            },
            forumCard = { courseId ->
                ForumCourseCardHost(organization, courseId, openWebPath, onOpen = { forumCourseId = courseId })
            },
            coursewareCard = { courseId ->
                CoursewareCourseCardHost(session, organization, courseId) { unitId ->
                    coursewareUnitId = unitId
                    coursewareCourseId = courseId
                }
            },
        )
        return
    }
    CoursesListContent(
        vm = vm,
        catalogueVm = catalogueVm,
        catalogueAvailable = catalogueAvailable,
        modifier = modifier,
        onOpenSettings = onOpenSettings,
        onCourseClick = { selectedCourseId = it },
        onOpenCatalogueCourse = { catalogueCourse = it },
        forumCard = forumOverviewCard(organization) { showsForumOverview = true },
    )
}

/** The Forum tile above the course list; null where the institution offers no overview. */
private fun forumOverviewCard(organization: Organization?, onOpen: () -> Unit): (@Composable () -> Unit)? =
    if (isForumOverviewAvailable(organization)) {
        { ForumOverviewCardHost(onOpen) }
    } else {
        null
    }

/**
 * Opens a page of the site in the system-default browser, given its path
 * relative to the Stud.IP installation root, as `return_to` expects it.
 *
 * A one-time web-login ticket opens it already logged in (OAuth→web handover).
 * A site that does not announce the route, or refuses a ticket, gets the plain
 * deeplink instead.
 */
@Composable
private fun rememberWebPathOpener(session: SessionState, organization: Organization?): (String) -> Unit {
    val context = LocalContext.current
    val handover = rememberSingleTask()
    val webLoginTicketClient: WebLoginTicketClient =
        koinInject { org.koin.core.parameter.parametersOf(session.jsonApiBaseUrl, session.orgId) }
    return { path ->
        val fallback = SiteUrls.webUrl(session.jsonApiBaseUrl, path)
        val webLoginRoute = organization?.webLoginRoute
        handover.launch {
            val url = if (webLoginRoute != null) {
                webLoginTicketClient.ticketUrl(webLoginRoute, path) ?: fallback
            } else {
                fallback
            }
            if (url != null) context.openInDefaultBrowser(url)
        }
    }
}

/**
 * "Meine Veranstaltungen" + "Verzeichnis" segment with its nav bar and help
 * sheet. Without [catalogueAvailable] the segment is gone and only the
 * person's own courses are shown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CoursesListContent(
    vm: CoursesViewModel,
    catalogueVm: CatalogueViewModel,
    catalogueAvailable: Boolean,
    modifier: Modifier,
    onOpenSettings: () -> Unit,
    onCourseClick: (String) -> Unit,
    onOpenCatalogueCourse: (Course) -> Unit,
    forumCard: (@Composable () -> Unit)?,
) {
    // 0 = Meine Veranstaltungen, 1 = Verzeichnis (mirrors the iOS Courses segment).
    var chosenMode by rememberSaveable { mutableIntStateOf(0) }
    // A directory chosen before the site's switch reached the app falls back.
    val mode = if (catalogueAvailable) chosenMode else 0
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.courses_help_title),
            body = stringResource(coursesHelpBody(catalogueAvailable)),
            icon = Icons.Default.School,
            onDismiss = { showHelp = false },
        )
    }
    // In the directory's tree, system-back pops one level before leaving the segment.
    BackHandler(enabled = mode == 1) {
        if (!catalogueVm.treeBack()) chosenMode = 0
    }
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(
                title = stringResource(R.string.tab_courses),
                trailing = {
                    StudAppHeaderActionMenu(
                        contentDescription = stringResource(CoursesR.string.courses_menu),
                    ) { dismiss ->
                        StudAppMenuItem(
                            icon = Icons.AutoMirrored.Filled.HelpOutline,
                            text = stringResource(R.string.menu_help),
                            onClick = {
                                dismiss()
                                showHelp = true
                            },
                        )
                        HorizontalDivider()
                        StudAppMenuItem(
                            icon = Icons.Default.Settings,
                            text = stringResource(CoursesR.string.courses_settings),
                            onClick = {
                                dismiss()
                                onOpenSettings()
                            },
                        )
                    }
                },
            )
            if (catalogueAvailable) {
                val mineLabel = stringResource(R.string.courses_seg_mine)
                val dirLabel = stringResource(R.string.courses_seg_directory)
                StudAppSegmented(
                    selection = mode,
                    options = listOf(0, 1),
                    onSelect = { chosenMode = it },
                    label = { if (it == 0) mineLabel else dirLabel },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (mode == 0) {
                MyCoursesContent(
                    viewModel = vm,
                    onCourseClick = { onCourseClick(it.id) },
                    header = forumCard,
                )
            } else {
                CatalogueContent(
                    viewModel = catalogueVm,
                    onOpenCourse = onOpenCatalogueCourse,
                )
            }
        }
    }
}
