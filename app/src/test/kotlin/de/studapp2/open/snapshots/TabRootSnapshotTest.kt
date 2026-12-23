// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.DEFAULT_HOME_WIDGETS
import de.studapp2.open.HomeActions
import de.studapp2.open.HomeContent
import de.studapp2.open.HomeContentState
import de.studapp2.open.HomeMode
import de.studapp2.open.HomeUiState
import de.studapp2.open.HomeWidgetCallbacks
import de.studapp2.open.LoadedProfileCard
import de.studapp2.open.ShellBottomBar
import de.studapp2.open.ShellState
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.ExternalLink
import de.studapp2.open.core.domain.ExternalLinkType
import de.studapp2.open.core.domain.HomeWidgetSetting
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.feature.courses.CourseDetailContent
import de.studapp2.open.feature.courses.CourseDetailData
import de.studapp2.open.feature.courses.CourseDetailNavigation
import de.studapp2.open.feature.courses.CoursesUiState
import de.studapp2.open.feature.courses.MyCoursesContent
import de.studapp2.open.feature.events.EventsActions
import de.studapp2.open.feature.events.EventsContent
import de.studapp2.open.feature.events.EventsSchedule
import de.studapp2.open.feature.events.EventsUiState
import de.studapp2.open.feature.files.CourseFilePreviews
import de.studapp2.open.feature.files.FilesActions
import de.studapp2.open.feature.files.FilesContent
import de.studapp2.open.feature.files.FilesState
import de.studapp2.open.feature.messages.MessageFilter
import de.studapp2.open.feature.messages.MessagesActions
import de.studapp2.open.feature.messages.MessagesContent
import de.studapp2.open.feature.messages.MessagesUiState
import de.studapp2.open.feature.settings.SettingsActions
import de.studapp2.open.feature.settings.SettingsContent
import de.studapp2.open.feature.settings.SettingsInfo
import de.studapp2.open.feature.settings.SettingsUiState
import kotlinx.coroutines.flow.flowOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference renders of the tab roots. Record with `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TabRootSnapshotTest {

    @Test
    fun courses() = snapshotMatrix("courses") {
        MyCoursesContent(
            state = CoursesUiState.Loaded(SnapshotFixtures.courses),
            semesters = listOf(SnapshotFixtures.semester),
            selectedSemester = SnapshotFixtures.semester,
            onSemesterSelect = {},
            onRefresh = {},
            onCourseClick = {},
        )
    }

    @Test
    fun events() = snapshotMatrix("events") {
        EventsContent(
            state = EventsUiState.Loaded(SnapshotFixtures.events),
            schedule = EventsSchedule(slots = SnapshotFixtures.slots),
            showPast = true,
            jumpTrigger = 0,
            actions = EventsActions(
                onRefresh = {},
                onEventClick = {},
                onSlotTap = {},
                onSlotColor = {},
                onSemesterSelect = {},
                onJumpToday = {},
                onTogglePast = {},
                onSubscribe = {},
                onExport = {},
                onSavePdf = {},
                onPrint = {},
                onSettings = {},
            ),
        )
    }

    @Test
    fun eventsTimetable() = snapshotMatrix("events_timetable") {
        EventsContent(
            state = EventsUiState.Loaded(SnapshotFixtures.events),
            schedule = EventsSchedule(
                slots = SnapshotFixtures.timetableSlots,
                semesters = listOf(SnapshotFixtures.semester),
                selectedSemester = SnapshotFixtures.semester,
                todayWeekday = 3,
            ),
            showPast = false,
            jumpTrigger = 0,
            actions = EventsActions(
                onRefresh = {},
                onEventClick = {},
                onSlotTap = {},
                onSlotColor = {},
                onSemesterSelect = {},
                onJumpToday = {},
                onTogglePast = {},
                onSubscribe = {},
                onExport = {},
                onSavePdf = {},
                onPrint = {},
                onSettings = {},
            ),
            startOnTimetable = true,
        )
    }

    @Test
    fun files() = snapshotMatrix("files") {
        FilesContent(
            state = FilesState(
                courses = SnapshotFixtures.courses,
                semesters = listOf(SnapshotFixtures.semester),
                selectedSemester = SnapshotFixtures.semester,
            ),
            actions = FilesActions(
                onCourseClick = {},
                onPersonalClick = {},
                onOpenFile = {},
                onDownloadFile = {},
                onRetry = {},
                onRefresh = {},
                onSemesterSelect = {},
                onOpenSettings = {},
                previews = CourseFilePreviews(files = { flowOf(SnapshotFixtures.files) }, onShown = {}),
            ),
        )
    }

    @Test
    fun messages() = snapshotMatrix("messages") {
        MessagesContent(
            state = MessagesUiState.Loaded(SnapshotFixtures.messages, MessageFilter.Inbox),
            unread = 2,
            bulkProgress = null,
            actions = MessagesActions(
                onMessageClick = {},
                onRefresh = {},
                onMarkAllRead = {},
                onMarkSelectedRead = {},
                onFilterSelect = {},
                onCompose = {},
                onOpenSettings = {},
            ),
        )
    }

    @Test
    fun home() = snapshotMatrix("home") { HomeFixture() }

    /** Every widget switched on: the current course and the messages too. */
    @Test
    fun homeAllWidgets() = snapshotMatrix("home_all_widgets") {
        HomeFixture(widgets = DEFAULT_HOME_WIDGETS.map { it.copy(visible = it.key != "blubber") })
    }

    /** Nothing cached yet: each block says so, and pinned courses stay away. */
    @Test
    fun homeEmpty() = snapshotMatrix("home_empty") {
        HomeFixture(ui = HomeUiState(), pinned = emptyList())
    }

    /** "Arrange Latest": dashed frames, handles, the hint and "Done" at the bottom. */
    @Test
    fun homeReordering() = snapshotMatrix("home_reordering") {
        HomeFixture(initialMode = HomeMode.Reordering)
    }

    @Test
    @Config(qualifiers = RobolectricDeviceQualifiers.MediumTablet)
    fun homeTablet() = snapshotMatrix("home_tablet") { HomeFixture() }

    /** The profile card at the top of the settings, initials standing in for the picture. */
    @Test
    fun profileCard() = snapshotMatrix("profile_card") {
        Box(Modifier.padding(16.dp)) {
            LoadedProfileCard(
                profile = UserProfile(
                    id = "u1",
                    username = "a.sample",
                    fullName = "Alex Sample",
                    firstName = "Alex",
                    lastName = "Sample",
                    email = "alex.sample@example.org",
                    avatarUrl = null,
                    roles = setOf("autor"),
                    orgId = "studip.example.org",
                ),
                orgName = "Sample University",
                pictureUrl = null,
            )
        }
    }

    @Test
    fun courseDetail() = snapshotMatrix("course_detail") {
        val course = SnapshotFixtures.courses.first().copy(
            courseType = "1",
            description = "Sorting, searching and graphs.",
        )
        CourseDetailContent(
            data = CourseDetailData(
                course = course,
                upcoming = SnapshotFixtures.homeEvents,
                semesterLabel = SnapshotFixtures.semester.title,
                lecturerNames = listOf("Prof. Dr. Ada Lovelace"),
                lecturerCount = 2,
                announcementCount = 1,
                announcementTopics = listOf("Exam registration is open"),
                participantCount = 48,
                isLecturer = true,
            ),
            navigation = CourseDetailNavigation(),
        )
    }

    @Test
    fun settings() = snapshotMatrix("settings") {
        SettingsContent(
            state = SettingsUiState(),
            info = SettingsInfo(
                orgName = "Sample University",
                appVersion = "1.0 (1)",
                hochschulLinks = listOf(
                    ExternalLink(type = ExternalLinkType.Homepage, url = "https://example.org"),
                    ExternalLink(type = ExternalLinkType.Library, url = "https://example.org/library"),
                ),
                orgSupportEmail = "support@example.org",
            ),
            actions = SettingsActions(),
        )
    }

    /**
     * The footer bar itself. The tab roots above stop at the content, so the
     * bar's glyphs on the aurora wash were never captured - and stayed
     * unreadable for a while because nothing rendered them.
     */
    @Test
    fun shellBottomBar() = snapshotMatrix("shell_bottom_bar") {
        ShellBottomBar(ShellState().apply { selected = 2 })
    }
}

/** The home cover with data like the iOS reference: two unread announcements, two new PDFs. */
@Composable
private fun HomeFixture(
    ui: HomeUiState = homeUi,
    widgets: List<HomeWidgetSetting> = DEFAULT_HOME_WIDGETS,
    pinned: List<Course> = SnapshotFixtures.courses.take(1),
    initialMode: HomeMode = HomeMode.Display,
) {
    HomeContent(
        state = HomeContentState(ui = ui, profileInitials = "SU", widgets = widgets, pinned = pinned),
        actions = HomeActions(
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
        ),
        initialMode = initialMode,
    )
}

private const val DAY = 86_400L

private val homeUi = HomeUiState(
    upcomingEvents = SnapshotFixtures.homeEvents,
    courseColorGroups = SnapshotFixtures.courses.associate { it.id to it.colorGroup },
    topAnnouncements = listOf(
        SnapshotFixtures.announcement,
        SnapshotFixtures.announcement.copy(
            id = "a2",
            title = "Re-registration for the summer term",
            mkdate = SnapshotFixtures.START - 2 * DAY,
        ),
    ),
    courses = SnapshotFixtures.courses,
    topMessages = SnapshotFixtures.messages.take(2).mapIndexed { i, m ->
        val html = "<!--HTML--><p>The lecture moves to <b>room 204</b> this week.</p>"
        m.copy(body = if (i == 0) html else "Register by Friday.")
    },
    recentFiles = listOf(
        SnapshotFixtures.files.first(),
        SnapshotFixtures.files.first().copy(
            id = "f3",
            name = "Exercise sheet 03.pdf",
            mkdate = SnapshotFixtures.START - 2 * DAY,
        ),
    ),
    totalUnreadAnnouncements = 3,
    totalUnreadMessages = 2,
)
