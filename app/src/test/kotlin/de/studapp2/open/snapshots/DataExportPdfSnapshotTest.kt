// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import de.studapp2.open.DataExportPdfTest
import de.studapp2.open.ExportPdfStyle
import de.studapp2.open.PDF_PAGE_HEIGHT
import de.studapp2.open.PDF_PAGE_WIDTH
import de.studapp2.open.PageNumber
import de.studapp2.open.buildExportPdfDocument
import de.studapp2.open.drawExportPdfPage
import de.studapp2.open.layoutExportPdf
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset

/**
 * Reference renders of the data-export PDF: the cover and the first page of
 * sections, drawn by the same code that draws the PDF pages, at twice the
 * PDF's resolution. Record with `recordRoborazziDebug`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "de")
class DataExportPdfSnapshotTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val options = RoborazziOptions(
        compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
    )

    private fun capture(name: String, pageIndex: (List<List<Any>>) -> Int) {
        val style = ExportPdfStyle(context)
        val document = buildExportPdfDocument(
            context,
            JSONObject(DataExportPdfTest.EXPORT_JSON),
            Instant.parse("2026-10-01T10:00:00Z"),
            ZoneOffset.UTC,
        )
        val pages = layoutExportPdf(context, document, style)
        val index = pageIndex(pages)
        val bitmap = Bitmap.createBitmap(PDF_PAGE_WIDTH * 2, PDF_PAGE_HEIGHT * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { scale(2f, 2f) }
        drawExportPdfPage(canvas, context, style, pages[index], PageNumber(index + 1, pages.size))
        bitmap.captureRoboImage("src/test/snapshots/$name.png", options)
    }

    @Test
    fun cover() = capture("export_pdf_cover") { 0 }

    @Test
    fun firstSections() = capture("export_pdf_sections") { pages ->
        pages.indexOfFirst { page -> page.any { it is de.studapp2.open.ExportPdfBlock.SectionHeader } }
    }
}
