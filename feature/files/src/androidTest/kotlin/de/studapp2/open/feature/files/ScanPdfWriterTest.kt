// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The platform PDF writer turns photographed pages into a readable A4 document. */
@RunWith(AndroidJUnit4::class)
class ScanPdfWriterTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "scan-test").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun photo(name: String, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.LTGRAY) }
        return File(dir, name).also { file -> file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
    }

    @Test
    fun everyPhotoBecomesOneA4Page() {
        val target = File(dir, "out.pdf")

        val ok = writeScanPdf(listOf(photo("a.jpg", 3000, 4000), photo("b.jpg", 4000, 3000)), target)

        assertTrue(ok)
        ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { pdf ->
                assertEquals(2, pdf.pageCount)
                pdf.openPage(0).use { page ->
                    assertEquals(A4_WIDTH_PT, page.width)
                    assertEquals(A4_HEIGHT_PT, page.height)
                }
            }
        }
        // Two camera-sized pages must stay small enough to upload comfortably.
        assertTrue("PDF is ${target.length()} bytes", target.length() < 8_000_000)
    }

    @Test
    fun anUnreadablePhotoIsSkippedAndNothingReadableMeansNoPdf() {
        val broken = File(dir, "broken.jpg").apply { writeText("not an image") }
        val target = File(dir, "out.pdf")

        assertFalse(writeScanPdf(listOf(broken), target))
        assertFalse(target.exists())
        assertTrue(writeScanPdf(listOf(broken, photo("c.jpg", 800, 1000)), target))
    }
}
