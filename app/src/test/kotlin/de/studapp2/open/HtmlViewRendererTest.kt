// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import de.studapp2.open.ui.components.StudAppHtmlView
import de.studapp2.open.ui.theme.StudAppTheme
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A web view whose renderer is gone gives way to a new one instead of ending the app. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class HtmlViewRendererTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a dead view is destroyed and replaced, and a page that keeps crashing shows as text`() {
        compose.setContent { StudAppTheme { StudAppHtmlView("<p>Hallo</p>", onOpenLink = {}) } }

        val first = webViews().single()
        endRenderer(first, crashed = false)
        val second = webViews().single()
        assertNotSame(first, second)
        assertTrue(shadowOf(first).wasDestroyCalled())

        endRenderer(second, crashed = true)
        endRenderer(webViews().single(), crashed = true)
        assertEquals(emptyList<WebView>(), webViews())
        compose.onNodeWithText("Hallo", substring = true).assertExists()
    }

    private fun endRenderer(view: WebView, crashed: Boolean) {
        val detail = mockk<RenderProcessGoneDetail> { every { didCrash() } returns crashed }
        compose.runOnUiThread { assertTrue(shadowOf(view).webViewClient.onRenderProcessGone(view, detail)) }
        compose.waitForIdle()
    }

    private fun webViews(): List<WebView> = compose.runOnIdle { webViewsIn(compose.activity.window.decorView) }

    private fun webViewsIn(view: View): List<WebView> = when (view) {
        is WebView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { webViewsIn(view.getChildAt(it)) }
        else -> emptyList()
    }
}
