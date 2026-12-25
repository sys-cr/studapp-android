// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.ExternalLink
import de.studapp2.open.core.domain.ExternalLinkType
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.feature.settings.AccessibilityReportScreen
import de.studapp2.open.feature.settings.AppearanceSettingsScreen
import de.studapp2.open.feature.settings.HiddenPeopleScreen
import de.studapp2.open.feature.settings.LanguageSettingsScreen
import de.studapp2.open.feature.settings.NotificationSettingsScreen
import de.studapp2.open.feature.settings.PrivacyPolicyScreen
import de.studapp2.open.feature.settings.SettingsActions
import de.studapp2.open.feature.settings.SettingsContent
import de.studapp2.open.feature.settings.SettingsInfo
import de.studapp2.open.feature.settings.SettingsPreferenceActions
import de.studapp2.open.feature.settings.SettingsUiState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A tall phone, so the whole settings root fits in one picture. */
private const val TALL_PHONE = "w393dp-h1750dp-normal-long-notround-any-440dpi-keyshidden-nonav"

/** Hidden on 1 Dec 2026, 09:00 UTC. */
private const val HIDDEN_AT = 1_796_115_600_000L

/**
 * Reference renders of the settings root in full and of its pages, to compare
 * with the iOS settings. Record with `recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsPagesSnapshotTest {

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun settingsFull() = snapshotMatrix("settings_full") {
        SettingsContent(
            state = SettingsUiState(sessionRemindersEnabled = true),
            info = SettingsInfo(
                orgName = "Sample University",
                appVersion = "1.0 (1)",
                hochschulLinks = listOf(
                    ExternalLink(type = ExternalLinkType.ItHelp, url = "https://example.org/it"),
                    ExternalLink(type = ExternalLinkType.Library, url = "https://example.org/library"),
                    ExternalLink(type = ExternalLinkType.Homepage, url = "https://example.org"),
                    ExternalLink(type = ExternalLinkType.CampusManagement, url = "https://example.org/campus"),
                ),
                orgSupportEmail = "support@example.org",
                hasHelp = true,
                hiddenPeople = listOf(HiddenAuthor("org", "a1", "Alex Example", HIDDEN_AT)),
            ),
            actions = SettingsActions(),
        )
    }

    @Test
    fun appearance() = snapshotMatrix("settings_appearance") {
        AppearanceSettingsScreen(
            state = SettingsUiState(),
            locationScheme = null,
            actions = SettingsPreferenceActions(),
            onBack = {},
        )
    }

    @Test
    fun notifications() = snapshotMatrix("settings_notifications") {
        NotificationSettingsScreen(
            state = SettingsUiState(notificationsEnabled = true, sessionRemindersEnabled = true),
            actions = SettingsPreferenceActions(),
            onBack = {},
        )
    }

    @Test
    fun language() = snapshotMatrix("settings_language") {
        LanguageSettingsScreen(
            state = SettingsUiState(studIpLanguageAvailable = true),
            actions = SettingsPreferenceActions(),
            onBack = {},
        )
    }

    @Test
    fun hiddenPeople() = snapshotMatrix("settings_hidden_people") {
        HiddenPeopleScreen(
            people = listOf(
                HiddenAuthor("org", "a1", "Alex Example", HIDDEN_AT),
                HiddenAuthor("org", "a2", "", HIDDEN_AT),
            ),
            onUnhide = {},
            onBack = {},
        )
    }

    @Test
    fun privacyPolicy() = snapshotMatrix("settings_privacy_policy") {
        PrivacyPolicyScreen(onBack = {}, institutionPrivacyUrl = "https://example.org/privacy")
    }

    @Test
    fun accessibility() = snapshotMatrix("settings_accessibility") {
        AccessibilityReportScreen(onReportEmail = {}, onBack = {})
    }
}
