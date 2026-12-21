// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.core.domain.ExternalLink
import de.studapp2.open.core.domain.ExternalLinkType
import de.studapp2.open.feature.settings.SettingsScreen
import de.studapp2.open.feature.settings.SettingsViewModel
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The accessibility checks over the settings and each of their pages, the
 * notifications page also with reminders on and with the permission refused.
 */
@RunWith(AndroidJUnit4::class)
class SettingsA11yTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun settingsPassAccessibilityChecks() = check(page = null)

    @Test
    fun appearancePassesAccessibilityChecks() = check(page = "settings.page.appearance")

    @Test
    fun notificationsPassAccessibilityChecks() = check(page = "settings.page.notifications")

    @Test
    fun notificationsWithRemindersPassAccessibilityChecks() = check(
        page = "settings.page.notifications",
        viewModel = SettingsViewModel(InMemoryAppPreferences(remindersOn = true, reminderLeadMinutes = 30)),
        shows = "settings.reminders.lead",
    )

    @Test
    fun notificationsWithRefusedRemindersPassAccessibilityChecks() = check(
        page = "settings.page.notifications",
        viewModel = SettingsViewModel(InMemoryAppPreferences()).also {
            it.setSessionReminders(enabled = false, requested = true)
        },
        shows = "settings.reminders.refused",
    )

    @Test
    fun privacyPassesAccessibilityChecks() = check(page = "settings.page.privacy")

    @Test
    fun languagePassesAccessibilityChecks() = check(page = "settings.page.language")

    private fun check(page: String?, viewModel: SettingsViewModel? = null, shows: String? = null) {
        composeRule.setContent {
            StudAppTheme {
                SettingsScreen(
                    orgName = "Sample University",
                    appVersion = "0.9 (4)",
                    hochschulLinks = listOf(ExternalLink(type = ExternalLinkType.Library, url = "https://example.org")),
                    orgSupportEmail = "support@example.org",
                    viewModel = viewModel,
                )
            }
        }
        page?.let {
            composeRule.onNodeWithTag(it).performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        // The state under test must be on screen, or the checks pass over nothing.
        shows?.let { composeRule.onNodeWithTag(it).performScrollTo().assertExists() }
        composeRule.enableAccessibilityChecks()
        composeRule.waitForIdle()
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }
}
