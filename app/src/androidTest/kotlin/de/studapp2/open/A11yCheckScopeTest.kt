// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What the accessibility checks actually catch – proven rather than assumed,
 * because a check that never fires would leave every screen that relies on it
 * green for the wrong reason.
 *
 * Result: touch targets are caught. **Contrast is not** – text at 1,1:1 passes.
 * Contrast is therefore covered where it can be computed exactly instead of
 * screenshotted: `TextContrastTest` in the design-token module measures every
 * text colour against every surface it is drawn on, including the translucent
 * layers composited over their base.
 */
@RunWith(AndroidJUnit4::class)
class A11yCheckScopeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aTouchTargetBelowTheMinimumIsCaught() {
        val failure = findingsFor {
            Text(
                text = "winzig",
                modifier = Modifier
                    .size(12.dp)
                    .clickable { },
            )
        }

        assertNotNull("A 12 dp target was accepted", failure)
        assertTrue("No touch target finding in: $failure", failure.orEmpty().contains("touch target", true))
    }

    @Test
    fun unreadableTextIsNotCaughtHereButByTheTokenMeasurements() {
        val failure = findingsFor {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.White),
            ) {
                Text(text = "1,1 zu 1", color = Color(0xFFF2F2F2), modifier = Modifier.size(200.dp))
            }
        }

        // Documenting the gap, not endorsing it: if a future library version
        // starts reporting contrast, this test fails and the comment above -
        // and the reliance on TextContrastTest - gets revisited.
        assertNull("Contrast is checked after all; revisit where contrast is covered", failure)
    }

    private fun findingsFor(content: @androidx.compose.runtime.Composable () -> Unit): String? {
        composeRule.setContent(content)
        composeRule.enableAccessibilityChecks()
        composeRule.waitForIdle()
        return runCatching { composeRule.onRoot().tryPerformAccessibilityChecks() }.exceptionOrNull()?.message
    }
}
