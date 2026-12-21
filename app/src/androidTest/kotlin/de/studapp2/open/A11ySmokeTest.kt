// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.view.WindowManager
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the Android accessibility checks over the first screen a signed-out user
 * sees. Any finding fails the test.
 *
 * What these checks actually cover is proven in `A11yCheckScopeTest`: touch
 * targets and labels, **not** contrast. Contrast is measured exactly rather
 * than screenshotted, in `TextContrastTest`.
 */
@RunWith(AndroidJUnit4::class)
class A11ySmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun firstScreenPassesAccessibilityChecks() {
        // The checks read a screenshot, which the secure-window flag blanks;
        // lift it for this test only so they see the screen at all.
        composeRule.runOnUiThread {
            composeRule.activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        composeRule.enableAccessibilityChecks()
        composeRule.waitForIdle()
        composeRule.onRoot().tryPerformAccessibilityChecks()
    }
}
