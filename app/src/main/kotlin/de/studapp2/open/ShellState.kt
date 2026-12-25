// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import de.studapp2.open.feature.courses.CourseQuickAction
import de.studapp2.open.feature.forum.ForumThreadRef

/**
 * Holds the cross-tab navigation + overlay state of [MainShell] in one place so
 * the shell and its child composables share a single source of truth.
 */
internal class ShellState {
    var selected by mutableIntStateOf(0)

    // Cross-tab course open (e.g. tapping an event title jumps to its course).
    var pendingCourseId by mutableStateOf<String?>(null)

    // Quick-action from a Home pinned card: open the course + auto-trigger an
    // action in its detail.
    var pendingCourseAction by mutableStateOf<CourseQuickAction?>(null)

    // Cross-tab "contact lecturer" → opens Messages composer pre-filled (id, name).
    var pendingComposeRecipientId by mutableStateOf<String?>(null)
    var pendingComposeRecipientName by mutableStateOf<String?>(null)

    // Tap a message in the Home "Recent messages" widget → Messages tab, detail pushed.
    var pendingMessageId by mutableStateOf<String?>(null)

    // Tap a session in the Home "Upcoming events" widget → Schedule tab, detail pushed.
    var pendingEventId by mutableStateOf<String?>(null)

    // Tap on the Home forum widget → Courses tab with the forums of all courses.
    var pendingForum by mutableStateOf<ForumRequest?>(null)

    // Settings overlay – sits above the tab content but BELOW the bottom bar,
    // mirroring the iOS safeAreaInset footer that stays visible during pushes.
    var showSettings by mutableStateOf(false)

    // Announcements overlay – reached from the Home "Announcements" widget.
    var showAnnouncements by mutableStateOf(false)

    // Recent-files overview overlay – reached from the Home "Recent files" widget.
    var showRecentFiles by mutableStateOf(false)

    // Chat overlay – reached from the Home chat tile and from a course detail.
    var showBlubber by mutableStateOf(false)

    // A course detail opens its own channel directly, not the whole list.
    var pendingBlubberThreadId by mutableStateOf<String?>(null)

    /** Settings, announcements, recent files or the chats lie over the tabs. */
    val coverShown: Boolean get() = showSettings || showAnnouncements || showRecentFiles || showBlubber

    /** Closes whichever cover is open and returns to the tab underneath. */
    fun closeCover() {
        showSettings = false
        showAnnouncements = false
        showRecentFiles = false
        showBlubber = false
        pendingBlubberThreadId = null
    }

    fun openCourse(id: String) {
        pendingCourseId = id
        selected = TAB_COURSES
    }
    fun openCourseAction(id: String, action: CourseQuickAction) {
        pendingCourseId = id
        pendingCourseAction = action
        selected = TAB_COURSES
    }

    /** Opens the chats, going straight into [threadId] when one is named. */
    fun openBlubber(threadId: String? = null) {
        pendingBlubberThreadId = threadId
        showBlubber = true
    }

    /**
     * Opens a course's own channel. The course is remembered, because the chat
     * covers the tab underneath and the tab forgets what it had open - without
     * this, leaving the channel would drop the reader on the course list
     * instead of back in the course they came from.
     */
    fun openBlubberFromCourse(courseId: String, threadId: String) {
        pendingCourseId = courseId
        openBlubber(threadId)
    }

    fun openMessage(id: String) {
        pendingMessageId = id
        selected = TAB_MESSAGES
    }
    fun openEvent(id: String) {
        pendingEventId = id
        selected = TAB_EVENTS
    }

    /** Opens the forums of all courses, going straight into [thread] when one is named. */
    fun openForums(thread: ForumThreadRef? = null) {
        pendingForum = ForumRequest(thread)
        selected = TAB_COURSES
    }
    fun openComposer(id: String, name: String?) {
        pendingComposeRecipientId = id
        pendingComposeRecipientName = name
        selected = TAB_MESSAGES
    }

    companion object {
        const val TAB_HOME = 0
        const val TAB_EVENTS = 1
        const val TAB_FILES = 2
        const val TAB_MESSAGES = 3
        const val TAB_COURSES = 4
    }
}

@Composable
internal fun rememberShellState(): ShellState = rememberSaveable(saver = ShellStateSaver) { ShellState() }

/** Persists [ShellState] across config changes / process death. */
private val ShellStateSaver = listSaver<ShellState, Any?>(
    save = {
        listOf(
            it.selected, it.pendingCourseId, it.pendingCourseAction?.name,
            it.pendingComposeRecipientId, it.pendingComposeRecipientName, it.pendingMessageId,
            it.showSettings, it.showAnnouncements,
            it.showRecentFiles, it.showBlubber, it.pendingBlubberThreadId,
            it.pendingEventId,
        )
    },
    restore = {
        ShellState().apply {
            selected = it[0] as Int
            pendingCourseId = it[1] as String?
            pendingCourseAction = (it[2] as String?)?.let {
                CourseQuickAction.valueOf(it)
            }
            pendingComposeRecipientId = it[3] as String?
            pendingComposeRecipientName = it[4] as String?
            pendingMessageId = it[5] as String?
            showSettings = it[6] as Boolean
            showAnnouncements = it[7] as Boolean
            showRecentFiles = it[8] as Boolean
            showBlubber = it[9] as Boolean
            pendingBlubberThreadId = it[10] as String?
            pendingEventId = it.getOrNull(11) as String?
        }
    },
)
