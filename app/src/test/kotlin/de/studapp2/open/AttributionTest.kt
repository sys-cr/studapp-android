// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import de.studapp2.open.core.domain.AppAttribution
import de.studapp2.open.core.domain.LicenseDocument
import de.studapp2.open.feature.settings.LicenseScreen
import de.studapp2.open.feature.settings.SettingsAboutSection
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Settings › About carries the app's Appropriate Legal Notices: author and
 * copyright, the licence with its additional terms under GPL-3.0 section 7,
 * the right to convey, the absence of warranty and the licence texts, which
 * ship inside the APK and open from there. The additional terms require these
 * notices to keep the author attribution and the licence notice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class AttributionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `the about section shows author, website and licence`() {
        val opened = mutableListOf<String>()
        var licensesOpened = 0
        compose.setContent {
            StudAppTheme {
                SettingsAboutSection(
                    appVersion = "1.0 (1)",
                    onOpenUrl = { opened += it },
                    onOpenLicenses = { licensesOpened++ },
                )
            }
        }

        compose.onNodeWithText(AppAttribution.AUTHOR).assertIsDisplayed()
        compose.onNodeWithText("GPL-3.0-or-later with additional terms").assertIsDisplayed()
        compose.onNodeWithText("studapp2.de").assertIsDisplayed().performClick()
        compose.onNodeWithText("Source code").assertDoesNotExist()
        compose.onNodeWithText("License").performClick()

        assertEquals(listOf("https://studapp2.de?from=app&lang=en"), opened)
        assertEquals(1, licensesOpened)
    }

    @Test
    fun `the about section states copyright, licence, the right to convey and the absence of warranty`() {
        compose.setContent {
            StudAppTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SettingsAboutSection(appVersion = "1.0 (1)", onOpenUrl = {}, onOpenLicenses = {})
                }
            }
        }

        compose.onNodeWithText(
            "Stud.App by Bodo Steffen (© 2026) is free software under the GNU GPL 3.0 or later with " +
                "additional terms under section 7. You may redistribute and modify it under these terms; " +
                "there is no warranty.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "de")
    fun `the about section states the legal notices in German`() {
        compose.setContent {
            StudAppTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SettingsAboutSection(appVersion = "1.0 (1)", onOpenUrl = {}, onOpenLicenses = {})
                }
            }
        }

        compose.onNodeWithText(
            "Stud.App von Bodo Steffen (© 2026) ist freie Software unter der GNU GPL 3.0 oder neuer mit " +
                "Zusatzbedingungen nach Abschnitt 7. Du darfst sie unter diesen Bedingungen weitergeben und " +
                "verändern; eine Gewährleistung gibt es nicht.",
        ).performScrollTo().assertIsDisplayed()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun `the additional terms open from the licence list`() {
        compose.setContent {
            StudAppTheme {
                LicenseScreen(onBack = {})
            }
        }

        compose.onNodeWithText("Additional terms (section 7)").performClick()
        val attribution = hasText("the author attribution \"Stud.App by Bodo Steffen\"", substring = true)
        compose.waitUntilAtLeastOneExists(attribution, timeoutMillis = 5_000)
        compose.onNode(attribution).assertIsDisplayed()
    }

    @Test
    fun `every licence text ships as an asset`() {
        val assets = ApplicationProvider.getApplicationContext<Application>().assets
        LicenseDocument.entries.forEach { document ->
            val text = assets.open(document.assetPath).bufferedReader().use { it.readText() }
            assertTrue("${document.assetPath} is empty", text.isNotBlank())
        }
    }

    @Test
    fun `the shipped third-party notices are the repository's`() {
        val assets = ApplicationProvider.getApplicationContext<Application>().assets
        val shipped = assets.open(LicenseDocument.ThirdPartyNotices.assetPath).bufferedReader().use { it.readText() }

        assertEquals(File("../THIRD-PARTY-NOTICES").readText(), shipped)
    }

    @Test
    fun `every text in legal ships, and the notices name each of them`() {
        val assets = ApplicationProvider.getApplicationContext<Application>().assets
        val shipped = assets.open(LicenseDocument.ComponentLicenses.assetPath).bufferedReader().use { it.readText() }
        val notices = File("../THIRD-PARTY-NOTICES").readText()

        val texts = File("../legal").listFiles().orEmpty()
        assertTrue("no licence text found", texts.isNotEmpty())
        texts.forEach { text ->
            assertTrue("${text.name} is not shipped", text.readText().trim('\n') in shipped)
            assertTrue("${text.name} is not in the notices", "legal/${text.name}" in notices)
        }
    }

    @Test
    fun `the shipped additional terms are the repository's`() {
        val assets = ApplicationProvider.getApplicationContext<Application>().assets
        val shipped = assets.open(LicenseDocument.SupplementalTerms.assetPath).bufferedReader().use { it.readText() }

        assertEquals(File("../SUPPLEMENTAL-TERMS.txt").readText(), shipped)
        listOf(
            "\"Stud.App by Bodo Steffen\"",
            "Author attribution (Section 7(b))",
            "Origin and modified versions (Section 7(c))",
            "Names and marks (Sections 7(d) and 7(e))",
            "4. Scope.",
            "5. Severability.",
        ).forEach { assertTrue("additional terms lack $it", shipped.contains(it)) }
    }
}
