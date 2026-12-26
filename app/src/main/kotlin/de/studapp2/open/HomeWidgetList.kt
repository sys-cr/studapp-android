// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.HomeWidgetSetting

/** Renders the visible home widgets in order, or, while [reordering], the
 *  same widgets framed for dragging. Widgets the organisation cannot back
 *  (see [homeWidgetCatalog]) are left out of both. */
@Composable
internal fun HomeWidgetList(
    config: List<HomeWidgetSetting>,
    reordering: Boolean,
    state: HomeUiState,
    callbacks: HomeWidgetCallbacks,
    mensaWidget: @Composable () -> Unit,
    blubberWidget: @Composable () -> Unit,
    onPersist: (List<HomeWidgetSetting>) -> Unit,
    pinnedCourses: @Composable () -> Unit = {},
    hasPinnedCourses: Boolean = false,
    mensaAvailable: Boolean = false,
    forumWidget: @Composable () -> Unit = {},
    forumAvailable: Boolean = false,
    blubberAvailable: Boolean = false,
) {
    // As on iOS, a widget with nothing to draw takes no place, not even in the arranging list.
    val shown = config.homeWidgetCatalog(mensaAvailable, forumAvailable, blubberAvailable)
        .filter { it.visible }
        .filter { it.key != WIDGET_PINNED || hasPinnedCourses }
        .filter { it.key != WIDGET_COURSES || state.currentCourse() != null }
        .map { it.key }
    // Drawn by the caller; everything else comes from the home state.
    val slots = mapOf(
        WIDGET_MENSA to mensaWidget,
        WIDGET_BLUBBER to blubberWidget,
        WIDGET_FORUM to forumWidget,
        WIDGET_PINNED to pinnedCourses,
    )
    val widget: @Composable (String) -> Unit = { key ->
        val slot = slots[key]
        if (slot != null) slot() else StateHomeWidget(key = key, state = state, callbacks = callbacks)
    }
    if (reordering) {
        HomeReorderList(keys = shown, onCommit = { onPersist(config.arranged(it)) }, content = widget)
    } else {
        shown.forEach { widget(it) }
    }
}

// ── widget config ──────────────────────────────────────────────────────

internal const val WIDGET_SCHEDULE = "schedule"
internal const val WIDGET_ANNOUNCEMENTS = "announcements"
internal const val WIDGET_COURSES = "courses"
internal const val WIDGET_MESSAGES = "messages"
internal const val WIDGET_FILES = "files"
internal const val WIDGET_MENSA = "mensa"
internal const val WIDGET_BLUBBER = "blubber"
internal const val WIDGET_FORUM = "forum"
internal const val WIDGET_PINNED = "pinned"

/** Default order + visibility, used until the user customises.
 *
 *  The same four as on iOS: the next dates, announcements, recent files and
 *  the pinned courses. Courses and messages have a tab of their own, so the
 *  overview does not repeat them until someone asks for it; mensa,
 *  blubber and forum stay opt-in (niche, and only useful where the org provides them).
 *  Every one of them is still in the editor, one switch away. */
internal val DEFAULT_HOME_WIDGETS = listOf(
    HomeWidgetSetting(WIDGET_SCHEDULE, true),
    HomeWidgetSetting(WIDGET_ANNOUNCEMENTS, true),
    HomeWidgetSetting(WIDGET_COURSES, false),
    HomeWidgetSetting(WIDGET_FILES, true),
    HomeWidgetSetting(WIDGET_MESSAGES, false),
    HomeWidgetSetting(WIDGET_PINNED, true),
    HomeWidgetSetting(WIDGET_MENSA, false),
    HomeWidgetSetting(WIDGET_BLUBBER, false),
    HomeWidgetSetting(WIDGET_FORUM, false),
)

/**
 * The widgets offered on the home cover and in its editor. Mensa only appears
 * when the organisation provides a usable mensa (`Organization.enabledMensaProvider`),
 * the forum only where the app can read it ([isForumOverviewAvailable]), and the
 * chats only where the site offers Blubber. A stored "on" for any stays in the
 * config untouched and simply shows nothing.
 */
internal fun List<HomeWidgetSetting>.homeWidgetCatalog(
    mensaAvailable: Boolean,
    forumAvailable: Boolean,
    blubberAvailable: Boolean,
): List<HomeWidgetSetting> = filter {
    when (it.key) {
        WIDGET_MENSA -> mensaAvailable
        WIDGET_FORUM -> forumAvailable
        WIDGET_BLUBBER -> blubberAvailable
        else -> true
    }
}

/**
 * iOS "Aktuelle Veranstaltung": the course of the next upcoming session, else
 * the first enrolled course, not a full enrolment list.
 */
private fun HomeUiState.currentCourse(): Course? =
    upcomingEvents.firstNotNullOfOrNull { ev -> courses.firstOrNull { it.id == ev.courseId } }
        ?: courses.firstOrNull()

@Composable
private fun StateHomeWidget(
    key: String,
    state: HomeUiState,
    callbacks: HomeWidgetCallbacks,
) {
    when (key) {
        WIDGET_SCHEDULE -> TodayHomeWidget(
            events = state.upcomingEvents,
            courseColorGroups = state.courseColorGroups,
            onClick = callbacks.onNavigateToEvents,
            onOpenEvent = { callbacks.onOpenEvent(it.id) },
        )
        WIDGET_ANNOUNCEMENTS -> AnnouncementsHomeWidget(
            items = state.topAnnouncements,
            totalUnread = state.totalUnreadAnnouncements,
            onClick = callbacks.onNavigateToAnnouncements,
        )
        WIDGET_COURSES -> state.currentCourse()?.let {
            CurrentCourseHomeWidget(course = it, onClick = callbacks.onNavigateToCourses)
        }
        WIDGET_MESSAGES -> MessagesHomeWidget(
            messages = state.topMessages,
            totalUnread = state.totalUnreadMessages,
            onClick = callbacks.onNavigateToMessages,
            onOpenMessage = callbacks.onOpenMessage,
        )
        // Recent-files widget opens the dedicated overview (mirrors iOS), not the
        // course-list Files tab.
        WIDGET_FILES -> RecentFilesHomeWidget(
            files = state.recentFiles,
            loading = state.loadingFiles,
            onClick = callbacks.onNavigateToRecentFiles,
        )
    }
}

/** Navigation callbacks for the home widget list, grouped to keep the
 *  parameter list small. */
internal data class HomeWidgetCallbacks(
    val onNavigateToEvents: () -> Unit,
    val onNavigateToCourses: () -> Unit,
    val onNavigateToAnnouncements: () -> Unit,
    val onNavigateToMessages: () -> Unit,
    val onNavigateToRecentFiles: () -> Unit,
    val onOpenMessage: (String) -> Unit,
    /** Opens one session in the schedule. */
    val onOpenEvent: (String) -> Unit = {},
)

@Composable
internal fun BlubberRemovalDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_blubber_remove_title)) },
        text = { Text(stringResource(R.string.home_blubber_remove_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.home_blubber_remove_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.home_blubber_remove_cancel)) }
        },
    )
}
