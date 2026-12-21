// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Event
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The accessibility checks over "Latest" with its blocks filled: the next
 * session, a cancelled one, an announcement and a pinned course tile.
 */
@RunWith(AndroidJUnit4::class)
class HomeA11yTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun latestPassesAccessibilityChecks() = check(darkTheme = false)

    @Test
    fun latestInDarkPassesAccessibilityChecks() = check(darkTheme = true)

    private fun check(darkTheme: Boolean) {
        composeRule.setContent {
            StudAppTheme(darkTheme = darkTheme) { Latest() }
        }
        composeRule.enableAccessibilityChecks()
        composeRule.waitForIdle()
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @Composable
    private fun Latest() {
        val now = System.currentTimeMillis() / 1000
        val course = Course(
            id = "c1", number = null, title = "Mediävistik II", subtitle = "Vorlesung", description = null,
            courseType = null, location = null, semesterId = "s1", orgId = "org", colorGroup = 3,
        )
        HomeContent(
            state = HomeContentState(
                ui = HomeUiState(
                    upcomingEvents = listOf(
                        event("e1", now + 1_800, cancelled = false),
                        event("e2", now + 7_200, cancelled = true),
                    ),
                    courseColorGroups = mapOf("c1" to 3),
                    topAnnouncements = listOf(
                        Announcement(
                            id = "a1",
                            title = "Raumänderung",
                            content = "",
                            mkdate = now,
                            expire = null,
                            authorId = null,
                            courseId = null,
                            orgId = "org",
                        ),
                    ),
                    courses = listOf(course),
                ),
                profileInitials = "SU",
                widgets = DEFAULT_HOME_WIDGETS,
                pinned = listOf(course),
            ),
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
        )
    }

    private fun event(id: String, start: Long, cancelled: Boolean) = Event(
        id = id, title = "Mediävistik II", description = null, start = start, end = start + 5_400,
        location = "Geb. 1101 · A310", courseId = "c1", eventType = null, orgId = "org", isCancelled = cancelled,
    )
}
