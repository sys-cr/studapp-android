// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.ui.components.StudAppPickerButton
import de.studapp2.open.ui.components.StudAppStepperButton
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The bar controls are the smallest tappable surfaces in the app; they have to
 * stay at or above the platform minimum touch target and expose a role.
 */
@RunWith(AndroidJUnit4::class)
class BarControlTouchTargetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val minimumTouchTarget = 48.dp

    @Test
    fun stepperArrowsAreAtLeastTheMinimumTouchTarget() {
        composeRule.setContent {
            StudAppTheme {
                StudAppStepperButton(
                    label = "Wintersemester 2026/27",
                    backwardContentDescription = PREVIOUS,
                    forwardContentDescription = NEXT,
                    onBackward = {},
                    onForward = {},
                )
            }
        }

        listOf(PREVIOUS, NEXT).forEach { description ->
            composeRule.onNodeWithContentDescription(description)
                .assertHeightIsAtLeast(minimumTouchTarget)
                .assertWidthIsAtLeast(minimumTouchTarget)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }
    }

    @Test
    fun pickerButtonIsAtLeastTheMinimumTouchTargetAndExposesItsRole() {
        composeRule.setContent {
            StudAppTheme {
                StudAppPickerButton(label = PICKER_LABEL, onClick = {})
            }
        }

        composeRule.onNodeWithText(PICKER_LABEL)
            .assertHeightIsAtLeast(minimumTouchTarget)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    private companion object {
        const val PREVIOUS = "Vorherige Woche"
        const val NEXT = "Nächste Woche"
        const val PICKER_LABEL = "Sommersemester 2026"
    }
}
