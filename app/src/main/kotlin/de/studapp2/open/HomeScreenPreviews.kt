// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Message
import de.studapp2.open.ui.theme.StudAppTheme

private const val PREVIEW_ORG = "org-1"
private const val PREVIEW_START = 1_789_000_000L

private val previewCourse = Course(
    id = "c1",
    number = null,
    title = "Algorithms and Data Structures",
    subtitle = "Lecture",
    description = null,
    courseType = null,
    location = null,
    semesterId = "sem-1",
    orgId = PREVIEW_ORG,
)

private val previewUiState = HomeUiState(
    upcomingEvents = listOf(
        Event(
            id = "e1",
            title = "Algorithms and Data Structures",
            description = null,
            start = PREVIEW_START,
            end = PREVIEW_START + 5_400L,
            location = "Room 101",
            courseId = previewCourse.id,
            eventType = null,
            orgId = PREVIEW_ORG,
        ),
    ),
    topAnnouncements = listOf(
        Announcement(
            id = "a1",
            title = "Library opening hours",
            content = "",
            mkdate = PREVIEW_START,
            expire = null,
            authorId = null,
            courseId = null,
            orgId = PREVIEW_ORG,
        ),
    ),
    courses = listOf(previewCourse),
    topMessages = listOf(
        Message(
            id = "m1",
            orgId = PREVIEW_ORG,
            subject = "Room change for Tuesday",
            body = "",
            senderId = null,
            senderName = "Course office",
            isRead = false,
            mkdate = PREVIEW_START,
        ),
    ),
    recentFiles = listOf(
        FileRef(
            id = "f1",
            name = "Lecture 01.pdf",
            description = null,
            mimeType = "application/pdf",
            size = 245_000L,
            mkdate = PREVIEW_START,
            chdate = PREVIEW_START,
            folderId = "folder-1",
            courseId = previewCourse.id,
            downloadUrl = null,
            orgId = PREVIEW_ORG,
        ),
    ),
    totalUnreadAnnouncements = 1,
    totalUnreadMessages = 1,
)

private val previewActions = HomeActions(
    onRefresh = {},
    onOpenSettings = {},
    onPersistWidgets = {},
    onOpenCourse = {},
    onCourseAction = { _, _ -> },
    widgets = HomeWidgetCallbacks(
        onNavigateToEvents = {},
        onNavigateToCourses = {},
        onNavigateToAnnouncements = {},
        onNavigateToMessages = {},
        onNavigateToRecentFiles = {},
        onOpenMessage = {},
    ),
)

@Composable
private fun HomePreview(state: HomeContentState) {
    StudAppTheme {
        HomeContent(state = state, actions = previewActions)
    }
}

@Preview(name = "Loaded", showBackground = true, heightDp = 1400)
@Preview(name = "Dark", showBackground = true, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, heightDp = 2400, fontScale = 2f)
@Composable
private fun HomeLoadedPreview() {
    HomePreview(
        HomeContentState(
            ui = previewUiState,
            profileInitials = "SU",
            widgets = DEFAULT_HOME_WIDGETS,
            pinned = listOf(previewCourse),
        ),
    )
}

@Preview(name = "Empty", showBackground = true, heightDp = 1000)
@Composable
private fun HomeEmptyPreview() {
    HomePreview(HomeContentState(ui = HomeUiState(), widgets = DEFAULT_HOME_WIDGETS))
}

@Preview(name = "Refreshing", showBackground = true, heightDp = 1000)
@Composable
private fun HomeRefreshingPreview() {
    HomePreview(
        HomeContentState(
            ui = HomeUiState(),
            profileInitials = "SU",
            widgets = DEFAULT_HOME_WIDGETS,
            refreshing = true,
        ),
    )
}
