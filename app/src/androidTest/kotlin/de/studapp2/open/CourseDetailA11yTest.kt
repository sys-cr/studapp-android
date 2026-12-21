// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.Event
import de.studapp2.open.feature.courses.CourseDetailContent
import de.studapp2.open.feature.courses.CourseDetailData
import de.studapp2.open.feature.courses.CourseDetailNavigation
import de.studapp2.open.ui.components.StudAppColorGroupPicker
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The accessibility checks over a course page and the course colour picker. */
@RunWith(AndroidJUnit4::class)
class CourseDetailA11yTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun coursePagePassesAccessibilityChecks() = check(darkTheme = false) { CoursePage() }

    @Test
    fun coursePageInDarkPassesAccessibilityChecks() = check(darkTheme = true) { CoursePage() }

    @Test
    fun colourPickerPassesAccessibilityChecks() = check(darkTheme = false) {
        StudAppColorGroupPicker(selected = 3, label = { "Farbe ${it + 1}" }, onSelect = {})
    }

    private fun check(darkTheme: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent { StudAppTheme(darkTheme = darkTheme) { content() } }
        composeRule.enableAccessibilityChecks()
        composeRule.waitForIdle()
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }

    @androidx.compose.runtime.Composable
    private fun CoursePage() {
        val now = System.currentTimeMillis() / 1000
        val course = Course(
            id = "c1",
            number = null,
            title = "Mediävistik II",
            subtitle = null,
            description = "Quellen und Methoden.",
            courseType = "1",
            location = null,
            semesterId = "s1",
            orgId = "org",
            colorGroup = 3,
        )
        CourseDetailContent(
            data = CourseDetailData(
                course = course,
                upcoming = listOf(event("e1", now + 1_800, false), event("e2", now + 90_000, true)),
                semesterLabel = "WiSe 2026/27",
                lecturerNames = listOf("Prof. Dr. Ada Lovelace"),
                lecturerCount = 1,
                announcementCount = 2,
                participantCount = 48,
                isLecturer = true,
            ),
            navigation = CourseDetailNavigation(),
        )
    }

    private fun event(id: String, start: Long, cancelled: Boolean) = Event(
        id = id,
        title = "Mediävistik II",
        description = null,
        start = start,
        end = start + 5_400,
        location = "Geb. 1101 · A310",
        courseId = "c1",
        eventType = null,
        orgId = "org",
        isCancelled = cancelled,
    )
}
