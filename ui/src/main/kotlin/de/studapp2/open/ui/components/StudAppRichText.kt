// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import androidx.core.text.HtmlCompat

/**
 * Renders an untrusted HTML body (Stud.IP news/forum/wiki/messages) as styled,
 * read-only Compose text.
 *
 * Security model: the HTML comes from the server or other users and is
 * treated as hostile. There is no WebView, no JavaScript, and no remote
 * resource loading. The HTML is parsed with [HtmlCompat] (which strips
 * script/style content and resolves the tag tree), then re-built into an
 * [AnnotatedString] from a strict allow-list of spans. Anything outside
 * the allow-list (images, embeds, colours, event handlers, unknown
 * schemes) is dropped silently – default-deny.
 *
 * Allowed: paragraphs and line breaks (via the parser's plain text),
 * bold, italic, underline, lists (bullets or numbers as text, nested
 * levels indented), tables (one line per row, cells separated, header
 * cells bold) and http/https links. Links are
 * [LinkAnnotation]s, so TalkBack lists them as links of their own and
 * opens them, and a tap opens them in the system browser.
 *
 * The body is cut to [RICH_TEXT_MAX_INPUT_LENGTH] characters before the
 * parser sees it, so a huge body cannot stall the screen.
 *
 * A link [fileLink] recognises as a file of the instance (also a relative
 * one) gets the file-type icon of the files area in front of its text
 * (decorative, not read out) and opens through [RichTextFileLink.onOpen]
 * instead of the browser.
 *
 * @param html Raw HTML body as delivered by the JSON:API.
 * @param style Base text style for the body copy.
 * @param linkColor Colour applied to link runs.
 * @param modifier Layout modifier for the text.
 * @param fileLink The instance file a link's `href` points to, or null; keep
 *   it stable (remembered), since the text is parsed again when it changes.
 */
@Composable
fun StudAppRichText(
    html: String,
    style: TextStyle,
    linkColor: Color,
    modifier: Modifier = Modifier,
    fileLink: ((href: String) -> RichTextFileLink?)? = null,
) {
    // Parsing HTML is not free; it happens once per body, not per recomposition.
    val annotated = remember(html, linkColor, fileLink) { safeAnnotatedString(html, linkColor, fileLink) }
    Text(text = annotated, modifier = modifier, style = style, inlineContent = fileIconContent)
}

/**
 * A link to a file of the instance: the MIME type its icon is chosen by
 * (null for the generic file icon) and what a tap does.
 */
@Immutable
data class RichTextFileLink(val mimeType: String?, val onOpen: () -> Unit)

private const val FILE_ICON_PREFIX = "studapp-file-icon:"

/** The inline icon of each file category, placed in front of a file link. */
private val fileIconContent: Map<String, InlineTextContent> = FileTypeBucket.entries.associate { bucket ->
    FILE_ICON_PREFIX + bucket.name to InlineTextContent(
        Placeholder(width = 1.5.em, height = 1.2.em, placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            StudAppFileTypeIcon(
                bucket = bucket,
                style = FileTypeIconStyle.INLINE,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
            )
        }
    }
}

/**
 * Parses [html] into a [Spanned] and rebuilds it as an [AnnotatedString]
 * keeping only the whitelisted span types. Pure function – no Compose or
 * Android-UI state, so it stays unit-testable.
 *
 * The parser puts an object replacement character (U+FFFC) where every
 * `<img>` stood, which renders as an "OBJ" box; those are dropped, and the
 * span positions shifted to match.
 */
internal fun safeAnnotatedString(
    html: String,
    linkColor: Color,
    fileLink: ((href: String) -> RichTextFileLink?)? = null,
): AnnotatedString {
    val spanned: Spanned = parse(html)
    val raw = spanned.toString()
    // shift[i] = how many replacement characters precede index i.
    val shift = IntArray(raw.length + 1)
    val kept = StringBuilder(raw.length)
    raw.forEachIndexed { i, c ->
        shift[i + 1] = shift[i] + if (c == OBJECT_REPLACEMENT) 1 else 0
        if (c != OBJECT_REPLACEMENT) kept.append(c)
    }
    val text = kept.toString().trimEnd()
    val position: (Int) -> Int = { it - shift[it.coerceIn(0, raw.length)] }
    val icons = fileIcons(spanned, text.length, position, fileLink)
    // Each icon is one character in front of its link; later positions move up by the icons before them.
    val place: (Int) -> Int = { index -> index + icons.keys.count { it < index } }
    return buildAnnotatedString {
        var cursor = 0
        icons.forEach { (start, bucket) ->
            append(text, cursor, start)
            appendInlineContent(FILE_ICON_PREFIX + bucket.name, alternateText = " ")
            cursor = start
        }
        append(text, cursor, text.length)
        applyWhitelistedSpans(spanned, Placement(text.length, position, place), linkColor, fileLink)
    }
}

/** Where a parsed span lands: cut to [limit], shifted by [position], then moved past the icons by [place]. */
private class Placement(val limit: Int, val position: (Int) -> Int, val place: (Int) -> Int)

/** The start of each file link in the kept text, with the category of its icon, in text order. */
private fun fileIcons(
    spanned: Spanned,
    limit: Int,
    position: (Int) -> Int,
    fileLink: ((String) -> RichTextFileLink?)?,
): Map<Int, FileTypeBucket> {
    if (fileLink == null) return emptyMap()
    return spanned.getSpans(0, spanned.length, URLSpan::class.java)
        .mapNotNull { span ->
            val start = position(spanned.getSpanStart(span))
            val end = position(spanned.getSpanEnd(span)).coerceAtMost(limit)
            val link = span.url?.let(fileLink)
            val placed = link != null && start >= 0 && end > start
            if (placed) start to FileTypeBucket.from(link?.mimeType.orEmpty()) else null
        }
        .sortedBy { it.first }
        .toMap()
}

private const val OBJECT_REPLACEMENT = '\uFFFC'

/** Longest HTML body the renderer parses (256 KiB); the rest is cut before parsing. */
const val RICH_TEXT_MAX_INPUT_LENGTH = 256 * 1_024

/**
 * The framework parser with the length limit applied first and lists and
 * tables handed to [StructureTagHandler]. Their tags are renamed beforehand:
 * the parser would otherwise turn every list item into a bullet span (which
 * the allow-list drops, losing the bullets and numbers) and ignore tables.
 */
private fun parse(html: String): Spanned {
    val limited = html.take(RICH_TEXT_MAX_INPUT_LENGTH)
    val prepared = STRUCTURE_TAG.replace(limited) { match ->
        "<" + match.groupValues[1] + STRUCTURE_PREFIX + match.groupValues[2].lowercase()
    }
    return HtmlCompat.fromHtml(prepared, HtmlCompat.FROM_HTML_MODE_COMPACT, null, StructureTagHandler())
}

/**
 * The plain text of an HTML body, for previews and quotes: what
 * [safeAnnotatedString] shows, without styling – in particular without the
 * U+FFFC box the parser leaves where an image stood.
 */
fun htmlToPlainText(html: String): String =
    parse(html).toString()
        .filterNot { it == OBJECT_REPLACEMENT }
        .trim()

/** Copies only allow-listed spans from [spanned] onto the builder. */
private fun AnnotatedString.Builder.applyWhitelistedSpans(
    spanned: Spanned,
    placement: Placement,
    linkColor: Color,
    fileLink: ((String) -> RichTextFileLink?)?,
) {
    for (span in spanned.getSpans(0, spanned.length, Any::class.java)) {
        val first = placement.position(spanned.getSpanStart(span))
        val last = placement.position(spanned.getSpanEnd(span)).coerceAtMost(placement.limit)
        if (first < 0 || last <= first) continue
        val start = placement.place(first)
        val end = placement.place(last)
        when (span) {
            is StyleSpan -> styleSpanStyle(span.style)?.let { addStyle(it, start, end) }
            is UnderlineSpan -> addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, end)
            is URLSpan -> applyLink(span.url, start, end, linkColor, fileLink)
        }
        // Every other span type (image, foreground/background colour,
        // size, custom) is intentionally ignored – default-deny.
    }
}

/** Maps a Typeface style flag to a Compose [SpanStyle], or null if unsupported. */
private fun styleSpanStyle(typefaceStyle: Int): SpanStyle? = when (typefaceStyle) {
    Typeface.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
    Typeface.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
    Typeface.BOLD_ITALIC ->
        SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
    else -> null
}

/**
 * Adds a link run: a file of the instance opens in the app (its icon is part
 * of the run), otherwise only http/https targets open in the browser; other
 * schemes are dropped.
 */
private fun AnnotatedString.Builder.applyLink(
    url: String?,
    start: Int,
    end: Int,
    linkColor: Color,
    fileLink: ((String) -> RichTextFileLink?)?,
) {
    val look = TextLinkStyles(style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
    val file = url?.let { fileLink?.invoke(it) }
    if (file != null) {
        addLink(LinkAnnotation.Clickable(FILE_LINK_TAG, look) { file.onOpen() }, start, end)
        return
    }
    val safe = url?.takeIf { isHttpUrl(it) } ?: return
    addLink(LinkAnnotation.Url(safe, look), start, end)
}

/** Tag of the link annotation of a file the app opens itself. */
internal const val FILE_LINK_TAG = "studapp-file"

/** True only for absolute http/https URLs – everything else is denied. */
private fun isHttpUrl(url: String): Boolean {
    val scheme = url.substringBefore(':', missingDelimiterValue = "").lowercase()
    return scheme == "http" || scheme == "https"
}
