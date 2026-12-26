// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import de.studapp2.open.core.connect.PendingConnectRequests
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.sync.BootstrapSyncCoordinator
import de.studapp2.open.data.sync.blubber.BlubberOutboxWorker
import de.studapp2.open.news.NewsSyncScheduler
import de.studapp2.open.reminders.SessionReminderSync
import de.studapp2.open.ui.components.BottomBarCover
import de.studapp2.open.ui.components.LocalBottomBarCover
import de.studapp2.open.ui.components.LocalBottomBarInset
import de.studapp2.open.ui.components.StudAppIcon
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.theme.LatoFamily
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppGradient
import de.studapp2.open.ui.theme.rememberHighContrast
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.widget.NextEventWidget
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

/** Main 5-tab shell shown once a session exists. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainShell(
    session: SessionState,
    onLogout: () -> Unit,
) {
    val shell = rememberShellState()
    BootstrapSync(session)
    UnsentChatMessages(session)
    AlreadyConnectedNotice()

    // Startup is fully drawn once the shell with the home content shows.
    ReportDrawn()
    // The content runs to the bottom edge and scrolls under the floating tab
    // bar; LocalBottomBarInset tells it how much the bar covers. While the
    // keyboard is open the bar steps aside and the content ends above the keyboard.
    val keyboardOpen = WindowInsets.isImeVisible
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }
    val barCover = remember { BottomBarCover() }
    Scaffold(
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ) { padding ->
        // The screens pad for the status bar themselves; the shell's top
        // padding counts as consumed so they do not add it a second time.
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.ime),
        ) {
            // Settings, announcements, recent files and the chats cover the
            // tabs, bar included, as the iOS full-screen covers do. So do the composers.
            val showsBar = !keyboardOpen && !shell.coverShown && !barCover.isActive
            CompositionLocalProvider(
                LocalBottomBarInset provides if (showsBar) barHeight else 0.dp,
                LocalBottomBarCover provides barCover,
            ) {
                ShellContent(
                    session = session,
                    shell = shell,
                    modifier = Modifier.fillMaxSize(),
                    onLogout = onLogout,
                )
            }
            if (showsBar) {
                ShellBottomBar(
                    shell = shell,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .onSizeChanged { barHeight = with(density) { it.height.toDp() } },
                )
            }
        }
    }
}

/**
 * A connect link that arrives while signed in is not taken up: the app is
 * connected to one site at a time. As on iOS, the person is told to sign out
 * first, and the link is dropped.
 */
@Composable
private fun AlreadyConnectedNotice() {
    val pendingConnect: PendingConnectRequests = koinInject()
    val request by pendingConnect.request.collectAsStateWithLifecycle()
    if (request != null) {
        AlertDialog(
            onDismissRequest = pendingConnect::consume,
            title = { Text(stringResource(R.string.connect_already_connected_title)) },
            text = { Text(stringResource(R.string.connect_already_connected_message)) },
            confirmButton = {
                TextButton(onClick = pendingConnect::consume) {
                    Text(stringResource(R.string.connect_already_connected_ok))
                }
            },
        )
    }
}

/**
 * Cold-start bootstrap sync – fire-and-forget once per session. Loads courses +
 * announcements into Room (screens render from the cache).
 */
@Composable
private fun BootstrapSync(session: SessionState) {
    val sessionWork: SessionWork = koinInject()
    // Reminders before sessions follow the stored sessions and the choice. The
    // planner is session work: sign-out stops it before it withdraws the plan.
    val reminderSync: SessionReminderSync = koinInject()
    val eventRepository: EventRepository = koinInject {
        org.koin.core.parameter.parametersOf(session.jsonApiBaseUrl, session.orgId)
    }
    LaunchedEffect(session.orgId) {
        sessionWork.enlistCurrent()
        reminderSync.run(session.orgId, eventRepository)
    }
    val context = LocalContext.current
    // The home-screen widget draws again on sign-in and after every sync that
    // changes the stored sessions.
    LaunchedEffect(session.orgId) {
        NextEventWidget.followStoredEvents(context.applicationContext, session.orgId, eventRepository)
    }
    // The app language may follow the Stud.IP profile: read it once per session.
    val userLanguage = rememberUserLanguageSync(session)
    LaunchedEffect(session.orgId) { userLanguage.refresh() }
    val syncCoordinator: BootstrapSyncCoordinator = koinInject {
        org.koin.core.parameter.parametersOf(session.jsonApiBaseUrl, session.orgId)
    }
    val organizations: OrganizationRepository = koinInject()
    LaunchedEffect(session.orgId) {
        // Enlisted as a whole: sign-out has to stop the whole run before it wipes.
        sessionWork.enlist(currentCoroutineContext().job)
        // Sign-out cancels the news poll; each session starts it again, at the
        // interval the site's discovery asks for.
        val interval = suspendCatching { organizations.getOrganizationById(session.orgId) }.getOrNull()
            ?.backgroundSyncIntervalMinutes
        NewsSyncScheduler.schedule(
            context.applicationContext,
            intervalMinutes = interval ?: NewsSyncScheduler.DEFAULT_INTERVAL_MINUTES,
        )
        suspendCatching {
            syncCoordinator.bootstrap(
                orgId = session.orgId,
                semesterId = "",
            )
        }
    }
}

/** Sends queued chat messages while the app is on screen, whichever page shows. */
@Composable
private fun UnsentChatMessages(session: SessionState) {
    val outboxWorker: BlubberOutboxWorker = koinInject {
        org.koin.core.parameter.parametersOf(session.jsonApiBaseUrl, session.orgId)
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(session.orgId, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { outboxWorker.keepDraining(session.orgId) }
    }
}

/**
 * Footer: a capsule floating above the gesture area, as the iOS tab bar. The
 * page shows through slightly; the scheme's band washes over it. The active tab
 * sits on its own small capsule in the scheme's accent. In the high-contrast
 * and low-barrier modes the capsule is opaque.
 */
@Composable
internal fun ShellBottomBar(
    shell: ShellState,
    modifier: Modifier = Modifier,
) {
    val tabs = listOf(
        TabItem(stringResource(R.string.tab_home), StudAppSymbol.Home),
        TabItem(stringResource(R.string.tab_events), StudAppSymbol.Schedule),
        TabItem(stringResource(R.string.tab_files), StudAppSymbol.Files),
        TabItem(stringResource(R.string.tab_messages), StudAppSymbol.Mail),
        TabItem(
            label = stringResource(R.string.tab_courses_short),
            icon = StudAppSymbol.Seminar,
            spokenLabel = stringResource(R.string.tab_courses),
        ),
    )
    val colors = studAppColors()
    val opaque = rememberHighContrast()
    val shape = RoundedCornerShape(percent = 50)
    // In the dark the capsule is one step lighter than the page, as on iOS.
    val base = if (colors.isDark) colors.backgroundSecondary else colors.background
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .widthIn(max = TAB_BAR_MAX_WIDTH)
                .fillMaxWidth()
                .shadow(TAB_BAR_ELEVATION, shape, clip = false)
                .clip(shape)
                .background(base.copy(alpha = if (opaque) 1f else TAB_BAR_ALPHA))
                .background(colors.bandBrush, alpha = StudAppGradient.TAB_BAR_AURORA_ALPHA)
                .border(1.dp, colors.cardHairline, shape)
                .padding(Spacing.xs)
                .selectableGroup(),
        ) {
            tabs.forEachIndexed { index, tab ->
                val isSelected = !shell.showSettings && !shell.showAnnouncements && shell.selected == index
                ShellTabButton(
                    tab = tab,
                    selected = isSelected,
                    onClick = {
                        shell.showSettings = false
                        shell.showAnnouncements = false
                        shell.selected = index
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** One tab of the capsule: icon over label, the active one on a small capsule in the accent. */
@Composable
private fun ShellTabButton(
    tab: TabItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val tint = if (selected) colors.accentOnSoft else colors.onSurfaceVariant
    Column(
        modifier
            .heightIn(min = TAB_MIN_HEIGHT)
            .clip(RoundedCornerShape(percent = 50))
            .background(if (selected) colors.accentSoft else Color.Transparent)
            .semantics { contentDescription = tab.spokenLabel ?: tab.label }
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = Spacing.xxs, vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        StudAppIcon(tab.icon, contentDescription = null, size = 22.dp, tint = tint)
        BasicText(
            text = tab.label,
            modifier = Modifier.clearAndSetSemantics {},
            maxLines = 1,
            softWrap = false,
            // ~10sp (iOS 10pt Lato). The autosize floor lets labels fit on a
            // 320 dp screen and at large font scales.
            autoSize = TextAutoSize.StepBased(
                minFontSize = 7.sp,
                maxFontSize = 10.sp,
                stepSize = 0.5.sp,
            ),
            style = TextStyle(
                color = tint,
                fontFamily = LatoFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

/** Dispatches between the active tab and the overlays (Settings/Announcements/…). */
@Composable
private fun ShellContent(
    session: SessionState,
    shell: ShellState,
    modifier: Modifier,
    onLogout: () -> Unit,
) {
    // System back closes a cover; its own pages, composed below, go back first.
    BackHandler(enabled = shell.coverShown) { shell.closeCover() }
    when {
        shell.showSettings -> SettingsRoute(
            session = session,
            onBack = { shell.showSettings = false },
            onLogout = onLogout,
            orgInfo = rememberOrgSettingsInfo(session),
            modifier = modifier,
        )
        shell.showAnnouncements -> AnnouncementsRoute(
            session = session,
            onBack = { shell.showAnnouncements = false },
            modifier = modifier,
        )
        shell.showRecentFiles -> RecentFilesRoute(
            session = session,
            onBack = { shell.showRecentFiles = false },
            modifier = modifier,
        )
        shell.showBlubber -> BlubberRoute(
            session = session,
            initialThreadId = shell.pendingBlubberThreadId,
            onClose = {
                shell.showBlubber = false
                shell.pendingBlubberThreadId = null
            },
            modifier = modifier,
        )
        else -> ShellTab(session, shell, modifier)
    }
}

/** Renders the currently selected footer tab. */
@Composable
private fun ShellTab(
    session: SessionState,
    shell: ShellState,
    modifier: Modifier,
) {
    val openSettings = { shell.showSettings = true }
    when (shell.selected) {
        ShellState.TAB_HOME -> HomeTab(session, shell, modifier, openSettings)
        ShellState.TAB_EVENTS -> EventsRoute(
            session,
            modifier,
            openSettings,
            onOpenCourse = shell::openCourse,
            openEventId = shell.pendingEventId,
            onEventConsumed = { shell.pendingEventId = null },
        )
        ShellState.TAB_FILES -> FilesRoute(session, modifier, openSettings)
        ShellState.TAB_MESSAGES -> MessagesRoute(
            session,
            modifier,
            openSettings,
            composeRecipientId = shell.pendingComposeRecipientId,
            composeRecipientName = shell.pendingComposeRecipientName,
            onComposeConsumed = {
                shell.pendingComposeRecipientId = null
                shell.pendingComposeRecipientName = null
            },
            openMessageId = shell.pendingMessageId,
            onMessageConsumed = { shell.pendingMessageId = null },
        )
        ShellState.TAB_COURSES -> CoursesRoute(
            session, modifier, openSettings,
            openCourseId = shell.pendingCourseId,
            onCourseConsumed = { shell.pendingCourseId = null },
            openForum = shell.pendingForum,
            onForumConsumed = { shell.pendingForum = null },
            pendingAction = shell.pendingCourseAction,
            onActionConsumed = { shell.pendingCourseAction = null },
            onContactLecturer = { l -> if (l.userId != null) shell.openComposer(l.userId!!, l.name) },
            onMessageMember = { m -> shell.openComposer(m.id, m.name) },
            onOpenChatChannel = { courseId, threadId -> shell.openBlubberFromCourse(courseId, threadId) },
        )
    }
}

/** Home tab. */
@Composable
private fun HomeTab(
    session: SessionState,
    shell: ShellState,
    modifier: Modifier,
    openSettings: () -> Unit,
) {
    val homeVm: HomeViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    HomeScreen(
        session = session,
        viewModel = homeVm,
        onOpenSettings = openSettings,
        onNavigateToEvents = { shell.selected = ShellState.TAB_EVENTS },
        onOpenEvent = shell::openEvent,
        onNavigateToCourses = { shell.selected = ShellState.TAB_COURSES },
        onNavigateToAnnouncements = { shell.showAnnouncements = true },
        onNavigateToMessages = { shell.selected = ShellState.TAB_MESSAGES },
        onNavigateToRecentFiles = { shell.showRecentFiles = true },
        onNavigateToBlubber = { shell.openBlubber() },
        onNavigateToForums = shell::openForums,
        onOpenCourse = shell::openCourse,
        onCourseAction = shell::openCourseAction,
        onOpenMessage = shell::openMessage,
        modifier = modifier,
    )
}

private data class TabItem(
    val label: String,
    val icon: StudAppSymbol,
    /** What screen readers say when the label is shortened. */
    val spokenLabel: String? = null,
)

/** Opacity of the capsule over the content scrolling underneath. */
private const val TAB_BAR_ALPHA = 0.96f

/** The capsule stays phone-sized on tablets. */
private val TAB_BAR_MAX_WIDTH: Dp = 560.dp

private val TAB_BAR_ELEVATION: Dp = 8.dp

/** Touch target of one tab; the label row may make it taller. */
private val TAB_MIN_HEIGHT: Dp = 52.dp
