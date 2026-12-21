// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.theme.studAppColors

/** Renders the configured home widgets: edit rows (reorder + toggle) in edit
 *  mode, otherwise the visible widgets in order. Widgets the organisation
 *  cannot back (see [homeWidgetCatalog]) are left out of both. */
@Composable
internal fun HomeWidgetList(
    config: List<HomeWidgetSetting>,
    editMode: Boolean,
    state: HomeUiState,
    callbacks: HomeWidgetCallbacks,
    mensaWidget: @Composable () -> Unit,
    blubberWidget: @Composable () -> Unit,
    onPersist: (List<HomeWidgetSetting>) -> Unit,
    pinnedCourses: @Composable () -> Unit = {},
    mensaAvailable: Boolean = false,
    onBlubberRemoved: () -> Unit = {},
) {
    val shown = config.homeWidgetCatalog(mensaAvailable)
    // Hiding the Blubber tile ends the chats on this device; it asks first (as on iOS).
    var confirmBlubberRemoval by remember { mutableStateOf(false) }
    if (confirmBlubberRemoval) {
        BlubberRemovalDialog(
            onConfirm = {
                confirmBlubberRemoval = false
                onPersist(config.toggled(WIDGET_BLUBBER))
                onBlubberRemoved()
            },
            onDismiss = { confirmBlubberRemoval = false },
        )
    }
    shown.forEachIndexed { index, setting ->
        if (editMode) {
            HomeWidgetEditRow(
                title = widgetTitle(setting.key),
                visible = setting.visible,
                canMoveUp = index > 0,
                canMoveDown = index < shown.lastIndex,
                onMoveUp = { onPersist(config.swappedKeys(setting.key, shown[index - 1].key)) },
                onMoveDown = { onPersist(config.swappedKeys(setting.key, shown[index + 1].key)) },
                onToggle = {
                    if (setting.key == WIDGET_BLUBBER && setting.visible) {
                        confirmBlubberRemoval = true
                    } else {
                        onPersist(config.toggled(setting.key))
                    }
                },
            )
        } else if (setting.visible) {
            HomeWidgetByKey(
                key = setting.key,
                state = state,
                onNavigateToEvents = callbacks.onNavigateToEvents,
                onNavigateToCourses = callbacks.onNavigateToCourses,
                onNavigateToAnnouncements = callbacks.onNavigateToAnnouncements,
                onNavigateToMessages = callbacks.onNavigateToMessages,
                onNavigateToRecentFiles = callbacks.onNavigateToRecentFiles,
                onOpenMessage = callbacks.onOpenMessage,
                mensaWidget = mensaWidget,
                blubberWidget = blubberWidget,
                pinnedCourses = pinnedCourses,
            )
        }
    }
}

// ── widget config ──────────────────────────────────────────────────────

private const val WIDGET_SCHEDULE = "schedule"
private const val WIDGET_ANNOUNCEMENTS = "announcements"
private const val WIDGET_COURSES = "courses"
private const val WIDGET_MESSAGES = "messages"
private const val WIDGET_FILES = "files"
private const val WIDGET_MENSA = "mensa"
private const val WIDGET_BLUBBER = "blubber"
private const val WIDGET_PINNED = "pinned"

/** Default order + visibility, used until the user customises.
 *
 *  The same four as on iOS: the next dates, announcements, recent files and
 *  the pinned courses. Courses and messages have a tab of their own, so the
 *  overview does not repeat them until someone asks for it; mensa and
 *  blubber stay opt-in (niche, and only useful where the org provides them).
 *  Every one of them is still in the editor, one switch away. */
internal val DEFAULT_HOME_WIDGETS = listOf(
    HomeWidgetSetting(WIDGET_SCHEDULE, true),
    HomeWidgetSetting(WIDGET_ANNOUNCEMENTS, true),
    HomeWidgetSetting(WIDGET_COURSES, false),
    HomeWidgetSetting(WIDGET_MESSAGES, false),
    HomeWidgetSetting(WIDGET_FILES, true),
    HomeWidgetSetting(WIDGET_PINNED, true),
    HomeWidgetSetting(WIDGET_MENSA, false),
    HomeWidgetSetting(WIDGET_BLUBBER, false),
)

/**
 * The widgets offered on the home cover and in its editor. Mensa only appears
 * when the organisation provides a usable mensa (`Organization.enabledMensaProvider`);
 * a stored "on" for it stays in the config untouched and simply shows nothing.
 */
internal fun List<HomeWidgetSetting>.homeWidgetCatalog(mensaAvailable: Boolean): List<HomeWidgetSetting> =
    filter { it.key != WIDGET_MENSA || mensaAvailable }

/** Swaps two widgets by key in the full config, so hidden entries keep their place. */
internal fun List<HomeWidgetSetting>.swappedKeys(a: String, b: String): List<HomeWidgetSetting> =
    swapped(indexOfFirst { it.key == a }, indexOfFirst { it.key == b })

private fun List<HomeWidgetSetting>.swapped(i: Int, j: Int) = toMutableList().also {
    if (i in indices && j in indices) {
        val t = it[i]
        it[i] = it[j]
        it[j] = t
    }
}

private fun List<HomeWidgetSetting>.toggled(key: String) = map {
    if (it.key == key) it.copy(visible = !it.visible) else it
}

@Composable
private fun widgetTitle(key: String): String = stringResource(
    when (key) {
        WIDGET_SCHEDULE -> R.string.home_today
        WIDGET_ANNOUNCEMENTS -> R.string.home_announcements
        WIDGET_MESSAGES -> R.string.home_messages
        WIDGET_FILES -> R.string.home_files
        WIDGET_MENSA -> R.string.home_mensa_title
        WIDGET_BLUBBER -> R.string.home_blubber
        WIDGET_PINNED -> R.string.home_pinned
        else -> R.string.home_courses
    },
)

@Composable
private fun HomeWidgetByKey(
    key: String,
    state: HomeUiState,
    onNavigateToEvents: () -> Unit,
    onNavigateToCourses: () -> Unit,
    onNavigateToAnnouncements: () -> Unit,
    onNavigateToMessages: () -> Unit,
    onNavigateToRecentFiles: () -> Unit,
    onOpenMessage: (String) -> Unit,
    mensaWidget: @Composable () -> Unit,
    blubberWidget: @Composable () -> Unit,
    pinnedCourses: @Composable () -> Unit,
) {
    when (key) {
        WIDGET_SCHEDULE -> TodayHomeWidget(
            events = state.upcomingEvents,
            courseColorGroups = state.courseColorGroups,
            onClick = onNavigateToEvents,
        )
        WIDGET_ANNOUNCEMENTS -> HomeWidget(
            title = stringResource(R.string.home_announcements),
            emptyText = stringResource(R.string.home_announcements_empty),
            rows = state.topAnnouncements.map { HomeRowData(primary = it.title, bold = !it.isRead) },
            onClick = onNavigateToAnnouncements,
            badge = state.totalUnreadAnnouncements.takeIf { it > state.topAnnouncements.size }?.toString(),
        )
        WIDGET_COURSES -> {
            // iOS "Aktuelle Veranstaltung": the course of the next upcoming session
            // (else the first enrolled course), not a full enrolment list.
            val current = state.upcomingEvents
                .firstNotNullOfOrNull { ev -> state.courses.firstOrNull { it.id == ev.courseId } }
                ?: state.courses.firstOrNull()
            CurrentCourseHomeWidget(course = current, onClick = onNavigateToCourses)
        }
        WIDGET_MESSAGES -> HomeWidget(
            title = stringResource(R.string.home_messages),
            emptyText = stringResource(R.string.home_messages_empty),
            rows = state.topMessages.map { msg ->
                HomeRowData(
                    primary = msg.subject,
                    secondary = msg.senderName,
                    bold = !msg.isRead,
                    onRowClick = { onOpenMessage(msg.id) },
                )
            },
            onClick = onNavigateToMessages,
            badge = state.totalUnreadMessages.takeIf { it > state.topMessages.size }?.toString(),
        )
        WIDGET_FILES -> HomeWidget(
            title = stringResource(R.string.home_files),
            emptyText = stringResource(R.string.home_files_empty),
            rows = state.recentFiles.map { HomeRowData(primary = it.name) },
            // Recent-files widget opens the dedicated overview (mirrors iOS), not the
            // course-list Files tab. The unused tab nav stays for callers that need it.
            onClick = onNavigateToRecentFiles,
        )
        WIDGET_MENSA -> mensaWidget()
        WIDGET_BLUBBER -> blubberWidget()
        WIDGET_PINNED -> pinnedCourses()
    }
}

@Composable
private fun HomeWidgetEditRow(
    title: String,
    visible: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggle: () -> Unit,
) {
    val colors = studAppColors()
    WidgetCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (visible) colors.onBackground else colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onToggle) {
                Icon(
                    if (visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = stringResource(
                        if (visible) R.string.home_widget_hide else R.string.home_widget_show,
                    ),
                    tint = colors.onBackground,
                )
            }
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(
                    Icons.Default.ArrowUpward,
                    contentDescription = stringResource(R.string.home_widget_up),
                    tint = colors.onBackground,
                )
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(
                    Icons.Default.ArrowDownward,
                    contentDescription = stringResource(R.string.home_widget_down),
                    tint = colors.onBackground,
                )
            }
        }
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
)

@Composable
private fun BlubberRemovalDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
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
