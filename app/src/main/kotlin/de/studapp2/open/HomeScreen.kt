// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import de.studapp2.open.ui.components.StudAppAvatarButton
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppHelpSheet
import de.studapp2.open.ui.components.StudAppMainNavBar
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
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
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val mensaProvider by viewModel.mensaProvider.collectAsStateWithLifecycle()
    val pinned by viewModel.pinnedCourses.collectAsStateWithLifecycle()
    val teaching by viewModel.teachingCourseIds.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()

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
            ui = state,
            profileInitials = profile?.initials.orEmpty(),
            avatarUrl = profile?.avatarUrl?.takeIf { isInstitutionPicture(it, session.jsonApiBaseUrl) },
            widgets = persisted.mergedWithDefaults(DEFAULT_HOME_WIDGETS),
            refreshing = refreshing,
            pinned = pinned,
            teaching = teaching,
            mensaAvailable = mensaProvider != null,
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContent(
    state: HomeContentState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
    mensaWidget: @Composable () -> Unit = {},
    blubberWidget: @Composable () -> Unit = {},
    pinEditor: @Composable (onDismiss: () -> Unit) -> Unit = {},
) {
    var editMode by rememberSaveable { mutableStateOf(false) }
    var showPinEditor by rememberSaveable { mutableStateOf(false) }

    StudAppPageBackground(modifier = modifier) {
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset()),
            ) {
                HomeHeader(
                    initials = state.profileInitials,
                    avatarUrl = state.avatarUrl,
                    editMode = editMode,
                    onDoneEdit = { editMode = false },
                    onAddWidget = { editMode = true },
                    onEditQuickActions = { showPinEditor = true },
                    onReorder = { editMode = true },
                    onOpenSettings = actions.onOpenSettings,
                )

                Column(
                    Modifier.padding(start = Spacing.l, top = Spacing.l, end = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(Spacing.l),
                ) {
                    HomeWidgetList(
                        config = state.widgets,
                        editMode = editMode,
                        state = state.ui,
                        callbacks = actions.widgets,
                        mensaWidget = mensaWidget,
                        blubberWidget = blubberWidget,
                        onPersist = actions.onPersistWidgets,
                        mensaAvailable = state.mensaAvailable,
                        onBlubberRemoved = actions.onBlubberRemoved,
                        pinnedCourses = {
                            if (state.pinned.isNotEmpty()) {
                                PinnedCoursesSection(
                                    pinned = state.pinned,
                                    teaching = state.teaching,
                                    onOpenCourse = actions.onOpenCourse,
                                    onCourseAction = actions.onCourseAction,
                                )
                            }
                        },
                    )
                }

                // Pinned-courses editor – lists every enrolled course with a pin toggle.
                if (showPinEditor) {
                    pinEditor { showPinEditor = false }
                }

                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }
}

/** Header: profile picture (opens the settings), title, edit-done / overflow menu. */
@Composable
private fun HomeHeader(
    initials: String,
    avatarUrl: String?,
    editMode: Boolean,
    onDoneEdit: () -> Unit,
    onAddWidget: () -> Unit,
    onEditQuickActions: () -> Unit,
    onReorder: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = studAppColors()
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
        trailing = {
            if (editMode) {
                IconButton(onClick = onDoneEdit) {
                    Icon(
                        imageVector = Icons.Default.Done,
                        contentDescription = stringResource(R.string.home_edit_done),
                        tint = colors.onBackground,
                    )
                }
            } else {
                HomeOverflowMenu(onAddWidget, onEditQuickActions, onReorder, onOpenSettings)
            }
        },
    )
}

@Composable
private fun HomeOverflowMenu(
    onAddWidget: () -> Unit,
    onEditQuickActions: () -> Unit,
    onReorder: () -> Unit,
    onOpenSettings: () -> Unit,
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
        // Divider separates the contextual help + settings footer from the
        // widget actions, mirroring the iOS menu's grouped Hilfe/Einstellungen.
        HorizontalDivider()
        StudAppMenuItem(
            icon = Icons.AutoMirrored.Filled.HelpOutline,
            text = stringResource(R.string.menu_help),
            onClick = {
                dismiss()
                showHelp = true
            },
        )
        StudAppMenuItem(
            icon = Icons.Default.Settings,
            text = stringResource(R.string.home_settings),
            onClick = {
                dismiss()
                onOpenSettings()
            },
        )
    }
}

/** Only a picture from the institution's own host over https may load. */
internal fun isInstitutionPicture(url: String, apiBaseUrl: String): Boolean {
    val picture = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    val api = runCatching { java.net.URI(apiBaseUrl) }.getOrNull() ?: return false
    return picture.scheme == "https" && picture.host != null && picture.host.equals(api.host, ignoreCase = true)
}
