// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import de.studapp2.open.core.domain.OrganizationDisclaimer
import de.studapp2.open.data.jsonapi.JsonApiServerProblem
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

/** The dialogs over the shell as a person uses them, English resources. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "en")
class RootNoticesTest {

    @get:Rule
    val compose = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val problem = JsonApiServerProblem(500, "app-connect-error", "0011223344")
    private val details = "HTTP status: 500\nCode: app-connect-error\nReference: 0011223344"
    private var dismissed = false

    private fun show(notice: ServerProblemNotice) = compose.setContent {
        StudAppTheme { ServerProblemDialog(notice, onDismiss = { dismissed = true }) }
    }

    @Test
    fun `the details of a problem can be copied and the notice stays`() {
        show(ServerProblemNotice(problem, supportAddress = null))

        compose.onNodeWithText("Copy details").performClick()

        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals(details, clip?.getItemAt(0)?.text.toString())
        assertFalse(dismissed)
        // Without an address there is nobody to write to.
        compose.onNodeWithText("Email support").assertDoesNotExist()
        compose.onNodeWithText("OK").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun `a problem can be mailed to the support address of the institution`() {
        show(ServerProblemNotice(problem, supportAddress = "support@example.org"))

        compose.onNodeWithText("Email support").performClick()

        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        val uri = intent.dataString.orEmpty()
        assertTrue(uri, uri.startsWith("mailto:support@example.org?subject="))
        assertTrue(uri, "Reference%3A%200011223344" in uri)
        assertTrue(dismissed)
    }

    @Test
    fun `what the server did not name is left out`() {
        show(ServerProblemNotice(JsonApiServerProblem(500, null, null), supportAddress = null))
        compose.onNodeWithText("Copy details").performClick()
        val clip = app.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals("HTTP status: 500", clip?.getItemAt(0)?.text.toString())
        assertNull(shadowOf(app).nextStartedActivity)
    }

    @Test
    fun `an open operator notice follows a language change`() {
        var language by mutableStateOf("en")
        var confirmed = 0
        compose.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.of(language)) }
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                StudAppTheme {
                    DisclaimerDialog(
                        OrganizationDisclaimer(de = "Deutscher Hinweis", en = "English notice", version = "v1"),
                        onConfirm = { confirmed++ },
                    )
                }
            }
        }
        compose.onNodeWithText("English notice").assertIsDisplayed()

        language = "de"
        compose.onNodeWithText("Deutscher Hinweis").assertIsDisplayed()
        compose.onNodeWithText("English notice").assertDoesNotExist()

        compose.onNodeWithText("Got it").performClick()
        assertEquals(1, confirmed)
    }
}
