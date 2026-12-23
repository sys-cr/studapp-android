// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.CurrentCourseHomeWidget
import de.studapp2.open.ui.theme.Spacing
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference renders of single home widgets. Record with `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class HomeSnapshotTest {

    @Test
    fun currentCourse() = withSolidPictures {
        // With the course's own picture, and below it a course without one.
        val (first, second) = SnapshotFixtures.courses
        snapshotMatrix("home_current_course") {
            Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                CurrentCourseHomeWidget(first.copy(avatarUrl = "https://example.org/course.png"), onClick = {})
                CurrentCourseHomeWidget(second, onClick = {})
            }
        }
    }
}
