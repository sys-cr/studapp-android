// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.viewinterop.AndroidView
import de.studapp2.open.ui.theme.studAppColors
import java.io.ByteArrayInputStream
import android.graphics.Color as AndroidColor

/** Links in authored text: the system's link blue, as on iOS, not the institution's colour. */
private const val LIGHT_LINK = "#007AFF"
private const val DARK_LINK = "#5AC8FA"

/**
 * Shows HTML as styled text instead of in a web view where none can draw:
 * previews and the snapshot tests. Text, emphasis, lists and links show,
 * pictures and table layout do not.
 */
val LocalHtmlAsText = staticCompositionLocalOf { false }

/**
 * Sanitized Stud.IP HTML with its layout: tables, figures, picture widths,
 * colours. Shown in a locked-down [WebView]:
 *
 * - The input must already have gone through `HtmlBodySanitizer`.
 * - JavaScript, file and content access, and every network load are off;
 *   [WebViewClient.shouldInterceptRequest] answers any request but the page
 *   itself with nothing, and a `default-src 'none'` content security policy
 *   only lets `data:` images and the inline styles through.
 * - A link opens only when tapped, only for `http`/`https`, and only through
 *   [onOpenLink] – never inside the view. A link with [appLinkScheme] goes to
 *   [onOpenAppLink] instead (the app opens it natively); every other scheme
 *   does nothing.
 * - The view does not scroll; it is as tall as its content, so the page
 *   around it scrolls. Wide tables scroll sideways inside it.
 *
 * When the system ends the page's renderer, a new view takes the place of the
 * dead one; a page that keeps crashing it shows as text ([HtmlAsText]).
 *
 * In dark mode the authors' inline colours are adapted ([HtmlDarkColors]).
 * Same stylesheet as the iOS `SafeHtmlBodyView`.
 */
@Composable
fun StudAppHtmlView(
    html: String,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    appLinkScheme: String? = null,
    onOpenAppLink: (String) -> Unit = {},
) {
    val colors = studAppColors()
    val openLink = rememberUpdatedState(onOpenLink)
    val openAppLink = rememberUpdatedState(onOpenAppLink)
    val links = remember(appLinkScheme) {
        AuthoredLinks(appLinkScheme, { openLink.value(it) }, { openAppLink.value(it) })
    }
    var crashes by remember(html) { mutableIntStateOf(0) }
    if (LocalHtmlAsText.current || LocalInspectionMode.current || crashes >= MAX_CRASHES) {
        HtmlAsText(html, links, modifier)
        return
    }
    val fontScale = LocalDensity.current.fontScale
    val document = remember(html, colors) {
        HtmlDocument.wrap(
            body = if (colors.isDark) HtmlDarkColors.adapted(html) else html,
            palette = HtmlDocument.Palette(
                text = colors.onBackground.hex(),
                link = if (colors.isDark) DARK_LINK else LIGHT_LINK,
                muted = colors.onSurfaceVariant.hex(),
                line = colors.separator.hex(),
                fill = colors.backgroundSecondary.hex(),
            ),
        )
    }
    // A web view whose renderer is gone must not be touched again; a new key
    // makes Compose release it and build another one.
    var generation by remember { mutableIntStateOf(0) }
    key(generation) {
        AndroidView(
            factory = { context ->
                lockedDownWebView(
                    context,
                    onRendererGone = { crashed ->
                        if (crashed) crashes++
                        generation++
                    },
                    onTap = links::open,
                )
            },
            update = { view ->
                view.settings.textZoom = (fontScale * PERCENT).toInt()
                if (view.tag != document) {
                    view.tag = document
                    view.loadDataWithBaseURL(null, document, "text/html", "utf-8", null)
                }
            },
            onRelease = WebView::destroy,
            modifier = modifier.fillMaxWidth(),
        )
    }
}

/**
 * Where a link an author wrote leads: `http`/`https` to [onOpenLink], the
 * app's own [appScheme] to [onOpenAppLink], every other scheme nowhere.
 */
internal class AuthoredLinks(
    appScheme: String?,
    private val onOpenLink: (String) -> Unit,
    private val onOpenAppLink: (String) -> Unit,
) {
    private val appScheme = appScheme?.lowercase()

    fun open(url: String) {
        val scheme = url.substringBefore(':', missingDelimiterValue = "").lowercase()
        when {
            scheme.isEmpty() -> Unit
            scheme == "https" || scheme == "http" -> onOpenLink(url)
            scheme == appScheme -> onOpenAppLink(url)
        }
    }
}

/** [html] as styled text, without pictures and table layout; a link opens through [links] only. */
@Composable
private fun HtmlAsText(html: String, links: AuthoredLinks, modifier: Modifier) {
    val colors = studAppColors()
    val linkColor = Color(AndroidColor.parseColor(if (colors.isDark) DARK_LINK else LIGHT_LINK))
    val text = remember(html, linkColor, links) {
        AnnotatedString.fromHtml(
            htmlForText(html),
            linkStyles = TextLinkStyles(SpanStyle(color = linkColor)),
            linkInteractionListener = { link -> (link as? LinkAnnotation.Url)?.let { links.open(it.url) } },
        )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = colors.onBackground,
        modifier = modifier.fillMaxWidth(),
    )
}

/** [html] for [AnnotatedString.fromHtml]: pictures dropped, table cells and rows kept apart. */
internal fun htmlForText(html: String): String = html
    .replace(Regex("<img\\b[^>]*>", RegexOption.IGNORE_CASE), "")
    .replace(Regex("</t[dh]>", RegexOption.IGNORE_CASE), " ")
    .replace(Regex("</tr>", RegexOption.IGNORE_CASE), "<br>")

/**
 * A web view that loads nothing; a tapped link goes to [onTap].
 * [onRendererGone] says that the view is dead, and whether its renderer
 * crashed rather than being ended to free memory.
 */
private fun lockedDownWebView(
    context: android.content.Context,
    onRendererGone: (crashed: Boolean) -> Unit,
    onTap: (url: String) -> Unit,
): WebView =
    WebView(context).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        settings.apply {
            javaScriptEnabled = false
            javaScriptCanOpenWindowsAutomatically = false
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            domStorageEnabled = false
            setGeolocationEnabled(false)
            setSupportMultipleWindows(false)
            builtInZoomControls = false
        }
        setBackgroundColor(AndroidColor.TRANSPARENT)
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        isLongClickable = false
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.hasGesture()) onTap(request.url.toString())
                return true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (request.url.scheme == "data") null else emptyResponse()

            /** Handled here; otherwise the system ends the whole app. */
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                onRendererGone(detail.didCrash())
                return true
            }
        }
    }

private fun emptyResponse() = WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

private const val PERCENT = 100

/** Renderer crashes after which a page is taken for the cause and shows as text. */
private const val MAX_CRASHES = 2

private fun Color.hex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

/** The page around a sanitized body. */
internal object HtmlDocument {
    /** Colours of the page, as CSS hex values. */
    data class Palette(val text: String, val link: String, val muted: String, val line: String, val fill: String)

    /** The body goes in after indentation is trimmed, so `<pre>` content keeps its spaces. */
    fun wrap(body: String, palette: Palette): String = head(palette) + "\n<body>\n" + body + "\n</body>\n</html>\n"

    private fun head(palette: Palette): String = """
        <!DOCTYPE html>
        <html>
        <head>
        <meta charset="UTF-8">
        <meta name="viewport" content="width=device-width, initial-scale=1.0">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; style-src 'unsafe-inline'">
        <style>
    """.trimIndent() + "\n" + textRules(palette) + "\n" + layoutRules(palette) + "\n</style>\n</head>"

    /** Type, links, lists, quotes and code. */
    private fun textRules(palette: Palette): String = """
          html, body {
            font-family: sans-serif;
            font-size: 16px;
            line-height: 1.5;
            margin: 0;
            padding: 0;
            color: ${palette.text};
            background: transparent;
            word-wrap: break-word;
            overflow-wrap: anywhere;
          }
          p { margin: 0 0 1em 0; }
          p:last-child { margin-bottom: 0; }
          a { color: ${palette.link}; }
          strong, b { font-weight: 600; }
          ul, ol { margin: 0 0 1em 1.25em; padding: 0; }
          li { margin: 0 0 0.25em 0; }
          h1, h2, h3, h4, h5, h6 { font-weight: 600; margin: 0 0 0.5em 0; line-height: 1.3; }
          h1 { font-size: 22px; }
          h2 { font-size: 20px; }
          h3 { font-size: 18px; }
          h4, h5, h6 { font-size: 16px; }
          blockquote {
            margin: 0 0 1em 0;
            padding: 0.25em 0 0.25em 0.75em;
            border-left: 3px solid ${palette.muted};
            color: ${palette.muted};
          }
          code, pre, .math-tex { font-family: monospace; font-size: 14px; }
          pre { white-space: pre-wrap; padding: 0.5em 0.75em; border-radius: 8px; background: ${palette.fill}; }
          img { max-width: 100%; height: auto; vertical-align: middle; }
          hr { border: none; border-top: 1px solid ${palette.muted}; margin: 1em 0; }
          sub, sup { font-size: 0.75em; line-height: 0; }
          mark { background: #FFE066; color: #000000; padding: 0 0.1em; }
    """.trimIndent()

    /** Output of Stud.IP's editor: figures, picture widths, tables; placeholders and external pictures. */
    private fun layoutRules(palette: Palette): String = """
          figure { margin: 0 0 1em 0; }
          figure.image img, figure.image_resized img { display: block; width: 100%; }
          figure.image:not(.image_resized) img { width: auto; max-width: 100%; }
          figcaption { font-size: 14px; color: ${palette.muted}; text-align: center; margin-top: 0.4em; }
          figure.table { overflow-x: auto; }
          table { border-collapse: collapse; margin: 0 0 1em 0; max-width: 100%; }
          figure.table table { margin-bottom: 0; }
          figure.table > table { width: 100%; }
          th, td { border: 1px solid ${palette.line}; padding: 0.35em 0.5em; vertical-align: top; text-align: start; }
          th { font-weight: 600; background: ${palette.fill}; }
          td > :last-child, th > :last-child { margin-bottom: 0; }
          td figure, th figure { margin: 0; }
          img[src^="studapp-file:"] {
            display: inline-block;
            min-width: 48px;
            min-height: 48px;
            border-radius: 8px;
            background: ${palette.fill};
          }
          a.studapp-external-image::before, span.studapp-external-image::before { content: "\1F5BC\FE0E\00A0"; }
          img.studapp-file-icon {
            display: inline-block;
            width: 1.25em;
            height: 1.25em;
            margin: 0 0.3em 0 0;
            vertical-align: -0.3em;
          }
          /* A typeset formula; a wide one on its own line scrolls sideways. */
          .studapp-formula-display { display: block; overflow-x: auto; text-align: center; padding: 0.5em 0.2em; }
          .studapp-formula-display img { max-width: none; }
          span.studapp-external-image { color: ${palette.muted}; }
    """.trimIndent()
}
