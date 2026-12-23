// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import de.studapp2.open.feature.settings.SettingsScreen
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The privacy page ends with the privacy policy, as on iOS, and back from there returns to it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class PrivacyPolicyLinkTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the privacy page opens the privacy policy and back returns to the page`() {
        val opened = mutableListOf<String>()
        compose.setContent {
            StudAppTheme {
                SettingsScreen(
                    institutionPrivacyUrl = "https://example.org/privacy",
                    onOpenUrl = { opened += it },
                )
            }
        }

        compose.onNodeWithTag("settings.page.privacy").performScrollTo().performClick()
        compose.onNodeWithTag("settings.privacy.policy").performScrollTo().performClick()
        compose.onNodeWithText("Responsible party").assertIsDisplayed()
        // The institution's own policy is linked on the same page, as on iOS.
        compose.onNodeWithText(INSTITUTION_LINK).performScrollTo().performClick()
        assertEquals(listOf("https://example.org/privacy"), opened)

        compose.onNodeWithContentDescription("Back to Settings").performScrollTo().performClick()
        // Back on the privacy page, which leads to the policy.
        compose.onNodeWithTag("settings.privacy.policy").assertIsDisplayed()

        compose.onNodeWithContentDescription("Back to Settings").performScrollTo().performClick()
        compose.onNodeWithTag("settings.page.privacy").assertExists()
    }

    private companion object {
        const val INSTITUTION_LINK = "Your university's privacy policy"
    }
}
