// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import androidx.core.content.FileProvider
import de.studapp2.open.core.domain.ScheduleSlot
import de.studapp2.open.ui.theme.StudAppColorScheme
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

// A4 landscape @72dpi.
private const val PAGE_W = 842
private const val PAGE_H = 595
private const val MARGIN = 36f
private const val GUTTER_W = 34f // hour-label column on the left
private const val BLOCK_LINE_H = 10f
private const val BLOCK_TEXT_INSET = 3f
private const val RGB = 0xFFFFFF
private const val LOG_TAG = "SchedulePdf"

/**
 * Localized labels drawn into the exported / printed weekly schedule grid
 * (resolved by the caller). [weekdays] is Monday..Sunday in display order
 * (only the days [TimetableLayout.weekdays] picks are drawn);
 * [printFailed] is the generic text the print dialog shows when writing fails.
 * [toneOf] and [timeOf] give a block its colour and its time as on screen.
 */
internal data class ScheduleLabels(
    val weekdays: List<String>,
    val printFailed: String,
    val toneOf: (ScheduleSlot) -> Int,
    val timeOf: (ScheduleSlot) -> String,
)

/**
 * Draws the weekly timetable grid onto a single landscape page: the same days
 * and hours as on screen ([TimetableLayout]), overlapping slots side by side.
 */
private fun drawSchedule(doc: PdfDocument, title: String, slots: List<ScheduleSlot>, labels: ScheduleLabels) {
    val page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, 1).create())
    drawSchedule(page.canvas, title, slots, labels)
    doc.finishPage(page)
}

internal fun drawSchedule(canvas: Canvas, title: String, slots: List<ScheduleSlot>, labels: ScheduleLabels) {
    val titlePaint = Paint().apply {
        textSize = 16f
        isFakeBoldText = true
        isAntiAlias = true
    }
    canvas.drawText(title, MARGIN, MARGIN, titlePaint)

    val gridTop = MARGIN + 24f
    val headerH = 20f
    val rowsTop = gridTop + headerH
    val gridLeft = MARGIN + GUTTER_W
    val gridRight = PAGE_W - MARGIN
    val gridBottom = PAGE_H - MARGIN
    val weekdays = TimetableLayout.weekdays(slots)
    val visible = TimetableLayout.visibleHours(slots)
    val dayWidth = (gridRight - gridLeft) / weekdays.size
    val hours = visible.last - visible.first + 1
    val rowH = (gridBottom - rowsTop) / hours
    val pxPerMin = rowH / 60f

    drawGridFrame(canvas, GridFrame(gridLeft, gridRight, rowsTop, gridBottom, dayWidth, rowH, visible))
    drawDayHeaders(canvas, weekdays.map { labels.weekdays.getOrElse(it - 1) { "" } }, gridLeft, gridTop, dayWidth)
    drawBlocks(canvas, slots, BlockLayout(gridLeft, rowsTop, dayWidth, pxPerMin, visible.first * 60, weekdays), labels)
}

private data class GridFrame(
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float,
    val dayWidth: Float,
    val rowH: Float,
    val hours: IntRange,
)

private fun drawGridFrame(canvas: Canvas, f: GridFrame) {
    val gridPaint = Paint().apply {
        color = 0xFFDDDDDD.toInt()
        strokeWidth = 0.5f
        isAntiAlias = true
    }
    val hourPaint = Paint().apply {
        textSize = 9f
        color = 0xFF888888.toInt()
        isAntiAlias = true
    }
    val count = f.hours.last - f.hours.first + 1
    for (h in 0..count) {
        val y = f.top + h * f.rowH
        canvas.drawLine(f.left, y, f.right, y, gridPaint)
        if (h < count) {
            canvas.drawText("%02d".format(Locale.ROOT, f.hours.first + h), MARGIN, y + 10f, hourPaint)
        }
    }
    var x = f.left
    while (x <= f.right + 0.1f) {
        canvas.drawLine(x, f.top, x, f.bottom, gridPaint)
        x += f.dayWidth
    }
}

private fun drawDayHeaders(canvas: Canvas, weekdays: List<String>, gridLeft: Float, gridTop: Float, dayWidth: Float) {
    val headerPaint = Paint().apply {
        textSize = 10f
        isFakeBoldText = true
        color = 0xFF444444.toInt()
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }
    weekdays.forEachIndexed { i, d ->
        canvas.drawText(d, gridLeft + dayWidth * (i + 0.5f), gridTop + 14f, headerPaint)
    }
}

private data class BlockLayout(
    val gridLeft: Float,
    val rowsTop: Float,
    val dayWidth: Float,
    val pxPerMin: Float,
    val firstMinute: Int,
    val weekdays: List<Int>,
)

private fun drawBlocks(canvas: Canvas, slots: List<ScheduleSlot>, l: BlockLayout, labels: ScheduleLabels) {
    val fillPaint = Paint().apply { isAntiAlias = true }
    val lanes = slots.groupBy { it.weekday }.values.fold(emptyMap<String, TimetableLayout.Lane>()) { all, day ->
        all + TimetableLayout.lanes(day)
    }
    for (slot in slots) {
        val rect = slotRect(slot, lanes[slot.id] ?: TimetableLayout.Lane(0, 1), l) ?: continue
        val tone = labels.toneOf(slot)
        fillPaint.color = tone
        canvas.drawRoundRect(rect, 4f, 4f, fillPaint)
        val lines = listOfNotNull(slot.displayTitle, labels.timeOf(slot), slot.location?.takeIf { it.isNotBlank() })
        val darkText = StudAppColorScheme.prefersDarkText(tone and RGB)
        drawBlockText(canvas, rect, lines, if (darkText) Color.BLACK else Color.WHITE)
    }
}

/** As many of [lines] as the block is high, each cut to its width; the first one always shows. */
private fun drawBlockText(canvas: Canvas, rect: RectF, lines: List<String>, lettering: Int) {
    val paint = TextPaint().apply {
        color = lettering
        textSize = 8f
        isAntiAlias = true
    }
    val fitting = ((rect.height() - BLOCK_TEXT_INSET) / BLOCK_LINE_H).toInt().coerceAtLeast(1)
    lines.take(fitting).forEachIndexed { i, line ->
        paint.isFakeBoldText = i == 0
        val text = TextUtils.ellipsize(line, paint, rect.width() - 2 * BLOCK_TEXT_INSET, TextUtils.TruncateAt.END)
        canvas.drawText(text.toString(), rect.left + BLOCK_TEXT_INSET, rect.top + BLOCK_LINE_H * (i + 1), paint)
    }
}

/** Page rectangle of a slot in its day column and [lane], or null for a day not on the grid. */
private fun slotRect(slot: ScheduleSlot, lane: TimetableLayout.Lane, l: BlockLayout): RectF? {
    val column = l.weekdays.indexOf(slot.weekday)
    if (column < 0) return null
    val top = (slot.startMinutes - l.firstMinute).coerceAtLeast(0) * l.pxPerMin
    val bottom = (TimetableLayout.displayEnd(slot) - l.firstMinute) * l.pxPerMin
    val laneWidth = l.dayWidth / lane.count
    val left = l.gridLeft + l.dayWidth * column + laneWidth * lane.index + 1.5f
    return RectF(left, l.rowsTop + top, left + laneWidth - 3f, l.rowsTop + bottom)
}

/** Builds the schedule PDF into the app cache and returns the file. */
private fun buildPdfFile(context: Context, title: String, slots: List<ScheduleSlot>, labels: ScheduleLabels): File {
    val doc = PdfDocument()
    drawSchedule(doc, title, slots, labels)
    val dir = File(context.cacheDir, "export").apply { mkdirs() }
    val file = File(dir, "studapp-stundenplan.pdf")
    file.outputStream().use { doc.writeTo(it) }
    doc.close()
    return file
}

/** Exports the schedule as a PDF and opens the system share sheet. */
internal fun exportSchedulePdf(context: Context, title: String, slots: List<ScheduleSlot>, labels: ScheduleLabels) {
    if (slots.isEmpty()) return
    runCatching {
        val file = buildPdfFile(context, title, slots, labels)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }
}

/** Hands the schedule to the Android print framework. */
internal fun printSchedule(context: Context, title: String, slots: List<ScheduleSlot>, labels: ScheduleLabels) {
    if (slots.isEmpty()) return
    runCatching {
        val pm = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print(title, SchedulePrintAdapter(title, slots, labels), null)
    }
}

/** Minimal [android.print.PrintDocumentAdapter] that renders the schedule grid. */
private class SchedulePrintAdapter(
    private val title: String,
    private val slots: List<ScheduleSlot>,
    private val labels: ScheduleLabels,
) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("studapp-stundenplan.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        val doc = PdfDocument()
        drawSchedule(doc, title, slots, labels)
        runCatching {
            FileOutputStream(destination.fileDescriptor).use { doc.writeTo(it) }
        }.onFailure {
            // The print dialog shows this text, so never the raw exception message.
            Log.w(LOG_TAG, "Schedule print write failed: ${it::class.java.simpleName}")
            callback.onWriteFailed(labels.printFailed)
            doc.close()
            return
        }
        doc.close()
        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
    }
}
