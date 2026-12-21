// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import de.studapp2.open.core.domain.AppAttribution
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.json.JSONObject
import java.io.File
import de.studapp2.open.ui.R as UiR

// The data export as an A4 PDF in the app's design, laid out like the iOS
// export: a cover page with the facts, the totals per section and what is not
// in the export, then the sections flowing across pages, each page with the
// brand header and a "page x / y" footer. Text stays text, so the PDF can be
// searched and read aloud.

internal const val PDF_PAGE_WIDTH = 595 // A4 at 72 dpi
internal const val PDF_PAGE_HEIGHT = 842
private const val MARGIN = 36f
private const val CONTENT_WIDTH = PDF_PAGE_WIDTH - 2 * MARGIN
private const val BRAND_STRIPE = 4f
private const val HEADER_ROW = 30f
private const val HEADER_HEIGHT = BRAND_STRIPE + HEADER_ROW + 1f
private const val FOOTER_HEIGHT = 23f
private const val CONTENT_TOP = HEADER_HEIGHT + 10f
private const val CONTENT_BOTTOM = PDF_PAGE_HEIGHT - FOOTER_HEIGHT - 6f - 4f

/** Space a page offers to the block stream. */
internal const val PDF_CONTENT_BUDGET = CONTENT_BOTTOM - CONTENT_TOP

/** Gap between two blocks, and the larger one before a heading that does not open the page. */
private const val BLOCK_GAP = 6f
private const val SECTION_GAP = 14f

private const val COVER_LABEL_WIDTH = 140f
private const val FACTS_PADDING = 6f
private const val ROW_LABEL_WIDTH = 125f
private const val LINE_FACTOR = 1.3f

private const val BRAND = 0xFF5D3DC0.toInt() // Campus Indigo (light)
private const val BRAND_TINT = 0x0F5D3DC0 // the brand at 6 %
private const val TEXT_PRIMARY = 0xFF1C1B1F.toInt()
private const val TEXT_SECONDARY = 0xFF6B6B76.toInt()
private const val DIVIDER = 0xFFE2E2E8.toInt()

/** Paints of the document, in Lato like the app (the platform font if it cannot be loaded). */
internal class ExportPdfStyle(context: Context) {
    private val regular = runCatching { ResourcesCompat.getFont(context, UiR.font.lato_regular) }.getOrNull()
        ?: Typeface.DEFAULT
    private val bold = runCatching { ResourcesCompat.getFont(context, UiR.font.lato_bold) }.getOrNull()
        ?: Typeface.DEFAULT_BOLD

    private fun paint(size: Float, color: Int, face: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = face
    }

    val wordmark = paint(15f, BRAND, bold)
    val headerCaption = paint(10f, TEXT_SECONDARY, regular)
    val footerCaption = paint(9f, TEXT_SECONDARY, regular)
    val coverTitle = paint(34f, TEXT_PRIMARY, bold)
    val coverSubtitle = paint(20f, BRAND, regular)
    val coverLabel = paint(12f, TEXT_SECONDARY, bold)
    val coverValue = paint(12f, TEXT_PRIMARY, regular)
    val heading = paint(15f, TEXT_PRIMARY, bold)
    val total = paint(12f, TEXT_PRIMARY, regular)
    val totalCount = paint(12f, TEXT_SECONDARY, regular).apply { textAlign = Paint.Align.RIGHT }
    val itemTitle = paint(13f, TEXT_PRIMARY, bold)
    val itemDetail = paint(10f, TEXT_SECONDARY, regular)
    val sectionTitle = paint(20f, TEXT_PRIMARY, bold)
    val sectionSubtitle = paint(10f, TEXT_SECONDARY, regular)
    val rowLabel = paint(10f, TEXT_SECONDARY, bold)
    val rowValue = paint(10f, TEXT_PRIMARY, regular)
    val brandFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND }
    val brandTint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BRAND_TINT }
    val divider = Paint().apply { color = DIVIDER }
    val headerSubtitle: String
    val footerNote: String

    init {
        headerSubtitle = context.getString(R.string.export_pdf_header_subtitle)
        footerNote = context.getString(R.string.export_pdf_footer_note, AppAttribution.AUTHOR)
    }
}

/** Splits [text] into lines no wider than [width], at spaces where it can, inside a word where it must. */
internal fun wrapText(text: String, paint: Paint, width: Float): List<String> =
    text.split('\n').flatMap { wrapParagraph(it, paint, width) }

private fun wrapParagraph(paragraph: String, paint: Paint, width: Float): List<String> = buildList {
    var line = ""
    paragraph.split(' ').filter { it.isNotEmpty() }.forEach { word ->
        val candidate = if (line.isEmpty()) word else "$line $word"
        if (paint.measureText(candidate) <= width) {
            line = candidate
        } else {
            if (line.isNotEmpty()) add(line)
            val pieces = breakWord(word, paint, width)
            addAll(pieces.dropLast(1))
            line = pieces.last()
        }
    }
    add(line)
}

/** A word wider than the line, cut into pieces that fit; the last piece starts the next line. */
private fun breakWord(word: String, paint: Paint, width: Float): List<String> = buildList {
    var rest = word
    while (paint.measureText(rest) > width) {
        val count = paint.breakText(rest, true, width, null).coerceAtLeast(1)
        add(rest.substring(0, count))
        rest = rest.substring(count)
    }
    add(rest)
}

/** Draws [text] wrapped to [width] from [top] (only measures without [canvas]); returns the height used. */
private fun Canvas?.lines(text: String, paint: Paint, x: Float, top: Float, width: Float): Float {
    val lineHeight = paint.textSize * LINE_FACTOR
    var y = top
    wrapText(text, paint, width).forEach { line ->
        this?.drawText(line, x, y + paint.textSize, paint)
        y += lineHeight
    }
    return y - top
}

/** One piece of the page stream; [draw] without a canvas measures. */
internal sealed interface ExportPdfBlock {
    fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float

    /** Headings get the larger gap above them. */
    val isHeading: Boolean get() = false

    data class CoverTitle(val title: String, val subtitle: String) : ExportPdfBlock {
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            var h = canvas.lines(title, style.coverTitle, MARGIN, top, CONTENT_WIDTH)
            h += canvas.lines(subtitle, style.coverSubtitle, MARGIN, top + h, CONTENT_WIDTH)
            return h
        }
    }

    /** The tinted box with creation date and university. */
    data class CoverFacts(val rows: List<ExportPdfRow>) : ExportPdfBlock {
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            val h = rows(null, top, style)
            if (canvas != null) {
                // The tint lies under the text, so it needs the height first.
                canvas.drawRoundRect(RectF(MARGIN, top, MARGIN + CONTENT_WIDTH, top + h), 8f, 8f, style.brandTint)
                rows(canvas, top, style)
            }
            return h
        }

        private fun rows(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            var h = FACTS_PADDING
            rows.forEach { row ->
                val labelHeight = canvas.lines(
                    row.label,
                    style.coverLabel,
                    MARGIN + FACTS_PADDING,
                    top + h,
                    COVER_LABEL_WIDTH,
                )
                val valueHeight = canvas.lines(
                    row.value,
                    style.coverValue,
                    MARGIN + FACTS_PADDING + COVER_LABEL_WIDTH,
                    top + h,
                    CONTENT_WIDTH - COVER_LABEL_WIDTH - 2 * FACTS_PADDING,
                )
                h += maxOf(labelHeight, valueHeight) + 1f
            }
            return h + FACTS_PADDING
        }
    }

    data class Heading(val text: String) : ExportPdfBlock {
        override val isHeading get() = true
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle) =
            canvas.lines(text, style.heading, MARGIN, top, CONTENT_WIDTH)
    }

    /** Section name and number of entries, the count right-aligned. */
    data class Total(val label: String, val count: Int) : ExportPdfBlock {
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            val countText = count.toString()
            val countWidth = style.totalCount.measureText(countText) + 12f
            val h = canvas.lines(label, style.total, MARGIN, top, CONTENT_WIDTH - countWidth)
            canvas?.drawText(countText, MARGIN + CONTENT_WIDTH, top + style.totalCount.textSize, style.totalCount)
            return h
        }
    }

    data object Rule : ExportPdfBlock {
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            canvas?.drawRect(MARGIN, top + 4f, MARGIN + CONTENT_WIDTH, top + 5f, style.divider)
            return 9f
        }
    }

    data class Exclusion(val exclusion: ExportPdfExclusion) : ExportPdfBlock {
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            val h = canvas.lines(exclusion.label, style.itemTitle, MARGIN, top, CONTENT_WIDTH)
            return h + canvas.lines(exclusion.reason, style.itemDetail, MARGIN, top + h, CONTENT_WIDTH)
        }
    }

    /** Section title, its explanation and a brand rule. */
    data class SectionHeader(val title: String, val subtitle: String) : ExportPdfBlock {
        override val isHeading get() = true
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            var h = canvas.lines(title, style.sectionTitle, MARGIN, top, CONTENT_WIDTH)
            h += canvas.lines(subtitle, style.sectionSubtitle, MARGIN, top + h, CONTENT_WIDTH)
            canvas?.drawRect(MARGIN, top + h + 1f, MARGIN + CONTENT_WIDTH, top + h + 2f, style.brandFill)
            return h + 3f
        }
    }

    data class Card(val card: ExportPdfCard) : ExportPdfBlock {
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            var h = canvas.lines(card.title, style.itemTitle, MARGIN, top, CONTENT_WIDTH)
            card.rows.forEach { row ->
                val labelHeight = canvas.lines(row.label, style.rowLabel, MARGIN, top + h, ROW_LABEL_WIDTH)
                val valueHeight = canvas.lines(
                    row.value,
                    style.rowValue,
                    MARGIN + ROW_LABEL_WIDTH + 4f,
                    top + h,
                    CONTENT_WIDTH - ROW_LABEL_WIDTH - 4f,
                )
                h += maxOf(labelHeight, valueHeight)
            }
            return h
        }
    }

    data class Empty(val title: String, val detail: String) : ExportPdfBlock {
        override fun draw(canvas: Canvas?, top: Float, style: ExportPdfStyle): Float {
            val h = canvas.lines(title, style.itemTitle, MARGIN, top, CONTENT_WIDTH)
            return h + canvas.lines(detail, style.itemDetail, MARGIN, top + h, CONTENT_WIDTH)
        }
    }
}

/** Gap above [block] when [previous] is above it on the same page; none at the top of a page. */
internal fun gapBefore(block: ExportPdfBlock, previous: ExportPdfBlock?): Float = when {
    previous == null -> 0f
    block.isHeading -> SECTION_GAP
    else -> BLOCK_GAP
}

/**
 * Packs [blocks] onto pages: a block goes to the next page only when it no
 * longer fits on this one, so sections flow on rather than each starting a
 * page. A heading moves on with the block after it rather than end a page.
 * A block taller than a page gets a page of its own.
 */
internal fun paginate(
    blocks: List<ExportPdfBlock>,
    budget: Float = PDF_CONTENT_BUDGET,
    height: (ExportPdfBlock) -> Float,
): List<List<ExportPdfBlock>> {
    val pages = mutableListOf<List<ExportPdfBlock>>()
    var current = mutableListOf<ExportPdfBlock>()
    var used = 0f
    blocks.forEachIndexed { index, block ->
        val h = height(block)
        val needed = h + gapBefore(block, current.lastOrNull())
        val next = blocks.getOrNull(index + 1)?.takeIf { block.isHeading }
        val keepWithNext = next?.let { gapBefore(it, block) + height(it) } ?: 0f
        if (used + needed + keepWithNext > budget && current.isNotEmpty()) {
            pages += current
            current = mutableListOf(block)
            used = h
        } else {
            current += block
            used += needed
        }
    }
    if (current.isNotEmpty()) pages += current
    return pages
}

/** The cover blocks, then – from a new page – every section with its entries or the empty note. */
internal fun layoutExportPdf(
    context: Context,
    document: ExportPdfDocument,
    style: ExportPdfStyle,
): List<List<ExportPdfBlock>> {
    val cover = document.cover
    val created = ExportPdfRow(context.getString(R.string.export_pdf_created), cover.created)
    val coverBlocks = buildList {
        add(
            ExportPdfBlock.CoverTitle(
                context.getString(R.string.export_pdf_title),
                context.getString(R.string.export_pdf_subtitle),
            ),
        )
        add(ExportPdfBlock.CoverFacts(listOf(created) + cover.facts))
        add(ExportPdfBlock.Heading(context.getString(R.string.export_pdf_totals_header)))
        cover.totals.forEach { (label, count) -> add(ExportPdfBlock.Total(label, count)) }
        add(ExportPdfBlock.Rule)
        add(ExportPdfBlock.Heading(context.getString(R.string.export_pdf_exclusions_title)))
        cover.exclusions.forEach { add(ExportPdfBlock.Exclusion(it)) }
    }
    val emptyTitle = context.getString(R.string.export_pdf_empty_title)
    val emptyDetail = context.getString(R.string.export_pdf_empty_detail)
    val sectionBlocks = document.sections.flatMap { section ->
        listOf(ExportPdfBlock.SectionHeader(section.title, section.subtitle)) +
            if (section.cards.isEmpty()) {
                listOf(ExportPdfBlock.Empty(emptyTitle, emptyDetail))
            } else {
                section.cards.map { ExportPdfBlock.Card(it) }
            }
    }
    val measure = { block: ExportPdfBlock -> block.draw(null, 0f, style) }
    return paginate(coverBlocks, height = measure) + paginate(sectionBlocks, height = measure)
}

/** Where a page stands in the document, for the "page x / y" footer. */
internal data class PageNumber(val number: Int, val total: Int)

/** Draws one page: brand header, [blocks], footer with "page x / y" from [page]. */
internal fun drawExportPdfPage(
    canvas: Canvas,
    context: Context,
    style: ExportPdfStyle,
    blocks: List<ExportPdfBlock>,
    page: PageNumber,
) {
    canvas.drawColor(android.graphics.Color.WHITE)
    // Header: brand stripe, wordmark and caption, divider.
    canvas.drawRect(0f, 0f, PDF_PAGE_WIDTH.toFloat(), BRAND_STRIPE, style.brandFill)
    val headerBaseline = BRAND_STRIPE + HEADER_ROW / 2 + style.wordmark.textSize / 3
    canvas.drawText(context.getString(R.string.app_name), MARGIN, headerBaseline, style.wordmark)
    val caption = style.headerSubtitle
    canvas.drawText(
        caption,
        PDF_PAGE_WIDTH - MARGIN - style.headerCaption.measureText(caption),
        headerBaseline,
        style.headerCaption,
    )
    canvas.drawRect(0f, HEADER_HEIGHT - 1f, PDF_PAGE_WIDTH.toFloat(), HEADER_HEIGHT, style.divider)

    var y = CONTENT_TOP
    var previous: ExportPdfBlock? = null
    blocks.forEach { block ->
        y += gapBefore(block, previous)
        y += block.draw(canvas, y, style)
        previous = block
    }

    // Footer: divider, note on the left, page counter on the right.
    val footerTop = PDF_PAGE_HEIGHT - FOOTER_HEIGHT
    canvas.drawRect(0f, footerTop, PDF_PAGE_WIDTH.toFloat(), footerTop + 1f, style.divider)
    val footerBaseline = footerTop + 1f + FOOTER_HEIGHT / 2 + style.footerCaption.textSize / 3
    canvas.drawText(style.footerNote, MARGIN, footerBaseline, style.footerCaption)
    val pageText = context.getString(R.string.export_pdf_page, page.number, page.total)
    canvas.drawText(
        pageText,
        PDF_PAGE_WIDTH - MARGIN - style.footerCaption.measureText(pageText),
        footerBaseline,
        style.footerCaption,
    )
}

/**
 * Runs [page] for each of [count] pages and reports the share done to
 * [onProgress] after each, yielding in between so a cancel is honoured.
 */
internal suspend fun forEachPageWithProgress(count: Int, onProgress: (Float) -> Unit, page: (Int) -> Unit) {
    repeat(count) { index ->
        page(index)
        onProgress((index + 1).toFloat() / count)
        yield()
    }
}

/**
 * Renders the export [text] (the JSON of the privacy view model) into a PDF
 * file, reporting the share of pages done to [onProgress] after each page.
 */
internal suspend fun renderExportPdf(context: Context, text: String, file: File, onProgress: (Float) -> Unit) {
    withContext(Dispatchers.Default) {
        val root = runCatching { JSONObject(text) }.getOrDefault(JSONObject())
        val style = ExportPdfStyle(context)
        val pages = layoutExportPdf(context, buildExportPdfDocument(context, root), style)
        val doc = PdfDocument()
        try {
            forEachPageWithProgress(pages.size, onProgress) { index ->
                val info = PdfDocument.PageInfo.Builder(PDF_PAGE_WIDTH, PDF_PAGE_HEIGHT, index + 1).create()
                val page = doc.startPage(info)
                drawExportPdfPage(page.canvas, context, style, pages[index], PageNumber(index + 1, pages.size))
                doc.finishPage(page)
            }
            withContext(Dispatchers.IO) { file.outputStream().use { doc.writeTo(it) } }
        } finally {
            doc.close()
        }
    }
}

/**
 * Renders the GDPR data export as an A4 PDF and opens the share sheet for it.
 * The file goes to cache/export, which sign-out clears.
 *
 * @param text the structured export JSON produced by the privacy view model.
 * @param onProgress share of pages rendered, from 0 to 1.
 * @return true on success; false if rendering or sharing failed (the caller shows an alert).
 */
suspend fun exportTextAsPdf(
    context: Context,
    fileName: String,
    text: String,
    onProgress: (Float) -> Unit = {},
): Boolean = suspendCatching {
    val dir = File(context.cacheDir, "export").apply { mkdirs() }
    val file = File(dir, fileName)
    renderExportPdf(context, text, file, onProgress)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}.isSuccess
