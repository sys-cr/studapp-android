// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.studapp2.open.ui.theme.StudAppTheme
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The step between photographed pages offers its four ways on, readably. */
@RunWith(AndroidJUnit4::class)
class DocumentCaptureDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val pages = (1..2).map { File(context.cacheDir, "dialog-test-$it.jpg").apply { writeText("x") } }

    @After
    fun tearDown() {
        pages.forEach { it.delete() }
    }

    @Test
    fun afterTwoPagesTheDialogOffersNextPageUploadRecogniseAndDiscard() {
        val capture = DocumentCapture(context, pages.map { it.path }, pendingPath = null)
        composeRule.enableAccessibilityChecks()
        composeRule.setContent { StudAppTheme { DocumentCaptureDialog(capture) } }

        val resources = context.resources
        composeRule.onNodeWithText(resources.getQuantityString(R.plurals.files_scan_pages_taken, 2, 2)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.files_scan_next_page)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.files_scan_upload_pdf)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.files_scan_recognise)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.files_scan_discard)).assertIsDisplayed()
        composeRule.onNode(isDialog()).tryPerformAccessibilityChecks()

        // A picture of the dialog for looking at after the run; lives only in the test app's cache.
        val image = composeRule.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File(context.cacheDir, "document-capture-dialog.png").outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
