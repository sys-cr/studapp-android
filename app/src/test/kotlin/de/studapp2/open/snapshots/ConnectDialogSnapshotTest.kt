// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import de.studapp2.open.feature.login.CameraDeniedDialog
import de.studapp2.open.feature.login.CameraExplanationDialog
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Reference renders of the camera prompts of the connect screen. Dialogs live
 * in a window of their own, so these capture the whole screen; light and dark,
 * font scale 1.0 and 2.0, one test each, named as [snapshotMatrix] names its images.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class ConnectDialogSnapshotTest {

    @get:Rule
    val compose = createComposeRule()

    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
    )

    private val explanation: @Composable () -> Unit = { CameraExplanationDialog(onContinue = {}, onDismiss = {}) }
    private val denied: @Composable () -> Unit = { CameraDeniedDialog(onDismiss = {}) }

    @Test
    fun cameraExplanationLight() = capture("connect_camera_explanation_light_font1.0", explanation)

    @Test
    @Config(fontScale = 2f)
    fun cameraExplanationLightLarge() = capture("connect_camera_explanation_light_font2.0", explanation)

    @Test
    @Config(qualifiers = "+night")
    fun cameraExplanationDark() = capture("connect_camera_explanation_dark_font1.0", explanation)

    @Test
    @Config(qualifiers = "+night", fontScale = 2f)
    fun cameraExplanationDarkLarge() = capture("connect_camera_explanation_dark_font2.0", explanation)

    @Test
    fun cameraDeniedLight() = capture("connect_camera_denied_light_font1.0", denied)

    @Test
    @Config(fontScale = 2f)
    fun cameraDeniedLightLarge() = capture("connect_camera_denied_light_font2.0", denied)

    @Test
    @Config(qualifiers = "+night")
    fun cameraDeniedDark() = capture("connect_camera_denied_dark_font1.0", denied)

    @Test
    @Config(qualifiers = "+night", fontScale = 2f)
    fun cameraDeniedDarkLarge() = capture("connect_camera_denied_dark_font2.0", denied)

    /** Light or dark and the font scale come from the test's configuration, as on a device. */
    private fun capture(file: String, dialog: @Composable () -> Unit) {
        compose.setContent {
            StudAppTheme {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                dialog()
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/snapshots/$file.png", options)
    }
}
