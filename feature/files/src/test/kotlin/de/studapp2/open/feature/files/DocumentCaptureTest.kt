// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.Manifest
import android.app.Application
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DocumentCaptureTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val launched = mutableListOf<Uri>()
    private var asked = 0

    private fun capture(photos: List<File> = emptyList(), writePdf: (List<File>, File) -> Boolean = { _, _ -> true }) =
        DocumentCapture(context, photos.map { it.path }, null, uriFor = { Uri.fromFile(it) }, writePdf = writePdf)
            .apply {
                launchCamera = { launched += it }
                requestCameraPermission = { asked++ }
            }

    private fun photo(name: String) = File(context.cacheDir, name).apply { writeText("photo") }

    @Test
    fun withoutThePermissionItIsAskedForBeforeTheCameraOpens() {
        val capture = capture()

        capture.start()
        assertEquals(1, asked)
        assertTrue(launched.isEmpty())

        capture.onPermissionResult(granted = true)
        assertEquals(1, launched.size)
        assertEquals(CapturePhase.Capturing, capture.phase)
    }

    @Test
    fun aRefusedPermissionIsExplainedAndLeadsBack() {
        val capture = capture()
        capture.start()

        capture.onPermissionResult(granted = false)
        assertEquals(CapturePhase.CameraDenied, capture.phase)
        assertTrue(launched.isEmpty())

        capture.acknowledge()
        assertEquals(CapturePhase.Idle, capture.phase)
    }

    @Test
    fun aCameraTheSystemRefusesDoesNotCrash() {
        shadowOf(context).grantPermissions(Manifest.permission.CAMERA)
        val capture = capture()
        capture.launchCamera = { throw SecurityException("no camera permission") }

        capture.start()

        assertEquals(CapturePhase.CameraDenied, capture.phase)
        assertEquals(0, asked)
    }

    @Test
    fun aFailedPdfKeepsThePhotosAndASuccessfulOneClearsThem() {
        val photo = photo("page-1.jpg")
        var works = false
        val handed = mutableListOf<Uri>()
        val capture = capture(listOf(photo)) { _, _ -> works }
        capture.onFile = { handed += it }

        capture.finishAndWait()
        assertEquals(CapturePhase.Failed, capture.phase)
        assertTrue(photo.exists())
        capture.acknowledge()
        assertEquals(CapturePhase.Review(1), capture.phase)

        works = true
        capture.finishAndWait()
        assertEquals(CapturePhase.Idle, capture.phase)
        assertFalse(photo.exists())
        assertEquals(1, handed.size)
    }

    @Test
    fun recognisedTextAndARunningRecognitionSurviveARecreatedScreen() {
        val page = photo("page-1.jpg").path

        val recognised = DocumentCapture.restored(context, listOf("", "", "Text", page))
        assertEquals(CapturePhase.Recognised("Text"), recognised.phase)
        assertEquals(listOf("", "", "Text", page), recognised.saveState())

        val reading = DocumentCapture.restored(context, listOf("", "reading", "", page))
        assertEquals(CapturePhase.Recognising, reading.phase)
        assertEquals(listOf("", "reading", "", page), reading.saveState())
    }

    private fun DocumentCapture.finishAndWait() = runBlocking {
        scope = CoroutineScope(coroutineContext)
        finish()
    }
}
