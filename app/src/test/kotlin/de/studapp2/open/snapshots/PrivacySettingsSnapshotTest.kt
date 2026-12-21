// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.feature.settings.PrivacySettingsScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference render of Settings › Privacy, ending with the privacy policy. Record with `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class PrivacySettingsSnapshotTest {

    @Test
    fun privacySettings() = snapshotMatrix("settings_privacy") {
        PrivacySettingsScreen(onBack = {})
    }
}
