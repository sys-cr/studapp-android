// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.mergedWithDefaults
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.feature.courses.CourseQuickAction
import de.studapp2.open.feature.forum.ForumThreadRef
import de.studapp2.open.ui.components.StudAppAvatarButton
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import kotlinx.coroutines.launch

/**
 * "Latest" – the first tab. The profile picture opens the settings; blocks show
 * the top items from the local cache and jump to the relevant tab. Mirrors the
 * iOS overview.
 */
@Composable
fun HomeScreen(
    session: SessionState,
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit,
    onNavigateToEvents: () -> Unit,
    onNavigateToCourses: () -> Unit,
    onNavigateToAnnouncements: () -> Unit,
    onNavigateToMessages: () -> Unit = {},
    onNavigateToRecentFiles: () -> Unit = {},
    onOpenCourse: (String) -> Unit = {},
    onCourseAction: (courseId: String, action: CourseQuickAction) -> Unit = { _, _ -> },
    onOpenMessage: (String) -> Unit = {},
    onNavigateToBlubber: () -> Unit = {},
    onNavigateToForums: (ForumThreadRef?) -> Unit = {},
    onOpenEvent: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val mensaProvider by viewModel.mensaProvider.collectAsStateWithLifecycle()
    val pinned by viewModel.pinnedCourses.collectAsStateWithLifecycle()
    val teaching by viewModel.teachingCourseIds.collectAsStateWithLifecycle()
    val organization = rememberOrganization(session)
    val profile by viewModel.profile.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.loadIdentityIfMissing()
        onPauseOrDispose { }
    }

    // Widget order + visibility, persisted in AppPreferences.
    val prefs: AppPreferences = org.koin.compose.koinInject()
    val scope = rememberCoroutineScope()
    val persisted by prefs.homeWidgets.collectAsStateWithLifecycle(emptyList())
    val onOpenUrl: (String) -> Unit = { url -> context.openInDefaultBrowser(url) }
    val blubberThreads: BlubberThreadRepository = org.koin.compose.koinInject()
    val blubberComments: BlubberCommentRepository = org.koin.compose.koinInject()
    val blubberOutbox: BlubberOutboxRepository = org.koin.compose.koinInject()

    HomeContent(
        state = HomeContentState(
            ui = remember(state, session.jsonApiBaseUrl) { state.withInstitutionPictures(session.jsonApiBaseUrl) },
            profileInitials = profile?.initials.orEmpty(),
            avatarUrl = profile?.avatarUrl?.takeIf { isInstitutionPicture(it, session.jsonApiBaseUrl) },
            widgets = persisted.mergedWithDefaults(DEFAULT_HOME_WIDGETS),
            refreshing = refreshing,
            pinned = pinned,
            teaching = teaching,
            mensaAvailable = mensaProvider != null,
            forumAvailable = isForumOverviewAvailable(organization),
        ),
        actions = HomeActions(
            onRefresh = viewModel::refresh,
            onOpenSettings = onOpenSettings,
            onPersistWidgets = { list -> scope.launch { prefs.setHomeWidgets(list) } },
            onOpenCourse = onOpenCourse,
            onCourseAction = onCourseAction,
            widgets = HomeWidgetCallbacks(
                onNavigateToEvents = onNavigateToEvents,
                onNavigateToCourses = onNavigateToCourses,
                onNavigateToAnnouncements = onNavigateToAnnouncements,
                onNavigateToMessages = onNavigateToMessages,
                onNavigateToRecentFiles = onNavigateToRecentFiles,
                onOpenMessage = onOpenMessage,
                onOpenEvent = onOpenEvent,
            ),
            onBlubberRemoved = {
                scope.launch {
                    blubberOutbox.deleteAll(session.orgId)
                    blubberComments.deleteAll(session.orgId)
                    blubberThreads.deleteAll(session.orgId)
                }
            },
        ),
        modifier = modifier,
        mensaWidget = {
            val provider = mensaProvider
            if (provider != null && provider.isPresentable) {
                MensaHomeWidget(provider = provider, orgId = session.orgId, onOpenUrl = onOpenUrl)
            }
        },
        blubberWidget = { BlubberHomeSlot(session = session, onOpen = onNavigateToBlubber) },
        forumWidget = { ForumHomeSlot(session = session, refreshing = refreshing, onOpen = onNavigateToForums) },
        pinEditor = { onDismiss -> PinCourseEditorSheet(viewModel = viewModel, onDismiss = onDismiss) },
    )
}

/** Everything [HomeContent] renders, already resolved from the view model and preferences. */
internal data class HomeContentState(
    val ui: HomeUiState,
    /** Initials standing in for the profile picture. */
    val profileInitials: String = "",
    /** Profile picture, already cleared for the institution's host. */
    val avatarUrl: String? = null,
    /** Widget order + visibility, merged with the defaults. */
    val widgets: List<HomeWidgetSetting>,
    val refreshing: Boolean = false,
    val pinned: List<Course> = emptyList(),
    val teaching: Set<String> = emptySet(),
    /** The organisation provides a usable mensa; without it the tile is not offered. */
    val mensaAvailable: Boolean = false,
    /** The app can read the institution's forums; without them the widget is not offered. */
    val forumAvailable: Boolean = false,
)

/** Callbacks for [HomeContent], grouped to keep its parameter list small. */
internal data class HomeActions(
    val onRefresh: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onPersistWidgets: (List<HomeWidgetSetting>) -> Unit,
    val onOpenCourse: (String) -> Unit,
    val onCourseAction: (courseId: String, action: CourseQuickAction) -> Unit,
    val widgets: HomeWidgetCallbacks,
    /** The Blubber tile was removed: the device's chat data goes too. */
    val onBlubberRemoved: () -> Unit = {},
)

/**
 * Stateless home cover. Pieces backed by injected services (mensa widget, pin
 * editor) come in as slots so this stays free of DI lookups.
 */
@Composable
internal fun HomeContent(
    state: HomeContentState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    mensaWidget: @Composable () -> Unit = {},
    blubberWidget: @Composable () -> Unit = {},
    forumWidget: @Composable () -> Unit = {},
    pinEditor: @Composable (onDismiss: () -> Unit) -> Unit = {},
    initialMode: HomeMode = HomeMode.Display,
) {
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    val reordering = mode == HomeMode.Reordering
    if (reordering) BackHandler { mode = HomeMode.Display }

    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            // No pull-to-refresh while arranging: the drag belongs to the handles.
            RefreshableUnless(reordering, state.refreshing, actions.onRefresh) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomBarInset()),
                ) {
                    HomeHeader(
                        initials = state.profileInitials,
                        avatarUrl = state.avatarUrl,
                        onAddWidget = { mode = HomeMode.AddingWidget },
                        onEditQuickActions = { mode = HomeMode.PinningCourses },
                        onReorder = { mode = if (reordering) HomeMode.Display else HomeMode.Reordering },
                        onOpenSettings = actions.onOpenSettings,
                    )
                    Column(
                        Modifier.padding(start = Spacing.l, top = Spacing.s, end = Spacing.l),
                        verticalArrangement = Arrangement.spacedBy(Spacing.l),
                    ) {
                        HomeWidgetList(
                            config = state.widgets,
                            reordering = reordering,
                            state = state.ui,
                            callbacks = actions.widgets,
                            mensaWidget = mensaWidget,
                            blubberWidget = blubberWidget,
                            onPersist = actions.onPersistWidgets,
                            mensaAvailable = state.mensaAvailable,
                            forumWidget = forumWidget,
                            forumAvailable = state.forumAvailable,
                            hasPinnedCourses = state.pinned.isNotEmpty(),
                            pinnedCourses = {
                                PinnedCoursesSection(
                                    pinned = state.pinned,
                                    teaching = state.teaching,
                                    onOpenCourse = actions.onOpenCourse,
                                    onCourseAction = actions.onCourseAction,
                                )
                            },
                        )
                    }
                    // Room below the last block, and for the arranging bar while it shows.
                    Spacer(Modifier.height(if (reordering) REORDER_BAR_ROOM else Spacing.xxl))
                }
            }
            if (reordering) {
                HomeReorderBar(
                    onDone = { mode = HomeMode.Display },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarInset()),
                )
            }
        }
        when (mode) {
            HomeMode.AddingWidget -> HomeWidgetAddSheet(
                config = state.widgets,
                mensaAvailable = state.mensaAvailable,
                forumAvailable = state.forumAvailable,
                onPersist = actions.onPersistWidgets,
                onBlubberRemoved = actions.onBlubberRemoved,
                onDismiss = { mode = HomeMode.Display },
            )
            HomeMode.PinningCourses -> pinEditor { mode = HomeMode.Display }
            else -> Unit
        }
    }
}

/** What the home cover is doing besides showing its widgets. */
internal enum class HomeMode { Display, AddingWidget, PinningCourses, Reordering }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RefreshableUnless(
    disabled: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (disabled) {
        content()
    } else {
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

/** Header: profile picture (opens the settings), title, the action menu. */
@Composable
private fun HomeHeader(
    initials: String,
    avatarUrl: String?,
    onAddWidget: () -> Unit,
    onEditQuickActions: () -> Unit,
    onReorder: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    StudAppMainNavBar(
        title = stringResource(R.string.home_title),
        leading = {
            StudAppAvatarButton(
                initials = initials,
                imageUrl = avatarUrl,
                contentDescription = stringResource(R.string.home_profile_a11y),
                onClick = onOpenSettings,
                modifier = Modifier.testTag("home.profile"),
            )
        },
        trailing = { HomeOverflowMenu(onAddWidget, onEditQuickActions, onReorder) },
    )
}

/** The iOS home menu: add widget, pin courses, arrange; help after a divider. */
@Composable
private fun HomeOverflowMenu(
    onAddWidget: () -> Unit,
    onEditQuickActions: () -> Unit,
    onReorder: () -> Unit,
) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    if (showHelp) {
        StudAppHelpSheet(
            title = stringResource(R.string.home_help_title),
            body = stringResource(R.string.home_help_body),
            icon = Icons.Default.GridView,
            onDismiss = { showHelp = false },
        )
    }
    StudAppHeaderActionMenu(
        contentDescription = stringResource(R.string.home_menu),
    ) { dismiss ->
        StudAppMenuItem(
            icon = Icons.Default.AddBox,
            text = stringResource(R.string.home_add_widget),
            onClick = {
                dismiss()
                onAddWidget()
            },
        )
        StudAppMenuItem(
            icon = Icons.Default.PushPin,
            text = stringResource(R.string.home_edit_quick_actions),
            onClick = {
                dismiss()
                onEditQuickActions()
            },
        )
        StudAppMenuItem(
            icon = Icons.Default.SwapVert,
            text = stringResource(R.string.home_reorder_widgets),
            onClick = {
                dismiss()
                onReorder()
            },
        )
        HorizontalDivider()
        StudAppMenuItem(
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            text = stringResource(R.string.menu_help),
            onClick = {
                dismiss()
                showHelp = true
            },
        )
    }
}

/** Leaves the last block above the arranging bar (hint and button). */
private val REORDER_BAR_ROOM = 120.dp

/** The same state with only those course pictures that may load. */
internal fun HomeUiState.withInstitutionPictures(apiBaseUrl: String): HomeUiState = copy(
    courses = courses.map { course ->
        val picture = course.avatarUrl
        if (picture == null || isInstitutionPicture(picture, apiBaseUrl)) course else course.copy(avatarUrl = null)
    },
)

/** Only a picture from the institution's own host over https may load. */
internal fun isInstitutionPicture(url: String, apiBaseUrl: String): Boolean {
    val picture = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    val api = runCatching { java.net.URI(apiBaseUrl) }.getOrNull() ?: return false
    return picture.scheme == "https" && picture.host != null && picture.host.equals(api.host, ignoreCase = true)
}
