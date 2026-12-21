// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.feature.settings.LicenseScreen
import de.studapp2.open.feature.settings.SettingsAboutSection
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Reference renders of the app's legal notices: Settings › About with the
 * attribution the additional terms under GPL-3.0 section 7 require, and the
 * licence texts it opens. Record with `recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class AttributionSnapshotTest {

    @Test
    fun settingsAbout() = snapshotMatrix("settings_about") {
        SettingsAboutSection(appVersion = "1.0 (1)", onOpenUrl = {}, onOpenLicenses = {})
    }

    @Test
    fun licenses() = snapshotMatrix("settings_licenses") {
        LicenseScreen(onBack = {})
    }
}
