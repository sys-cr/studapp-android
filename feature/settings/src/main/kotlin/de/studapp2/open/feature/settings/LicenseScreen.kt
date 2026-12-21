// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import de.studapp2.open.core.domain.LicenseDocument
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

/** Opens an asset by its path inside the APK. */
typealias AssetOpener = (String) -> InputStream

/**
 * Reads [document] through [open]. `null` when the asset is missing, unreadable
 * or empty – the screen then points to the repository instead. A
 * [LicenseDocument.tabular] text keeps its line breaks and spacing.
 */
fun readLicenseText(document: LicenseDocument, open: AssetOpener): String? =
    try {
        open(document.assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
            .takeIf { it.isNotBlank() }
            ?.let { if (document.tabular) it.replace("\r\n", "\n").trimEnd() else reflowLicenseText(it) }
    } catch (@Suppress("SwallowedException") e: IOException) {
        null
    }

/** A list item at the start of a line: "1.", "a)", "-", "*" or "•" followed by a space. */
private val LIST_ITEM = Regex("""^(\d+\.|[a-z]\)|[-*•])\s""")
private val MARKDOWN_HEADING = Regex("""^#+\s+""")
private val SPACES = Regex("""\s+""")

/**
 * The licence files are wrapped at a fixed width; on a phone that gives ragged
 * lines. Lines of a paragraph are joined so the text flows with the screen;
 * blank lines and list items keep their breaks, Markdown heading marks go.
 */
fun reflowLicenseText(text: String): String =
    text.replace("\r\n", "\n")
        .split(Regex("""\n\s*\n"""))
        .map { paragraph ->
            paragraph.lines()
                .map { it.trim().replace(MARKDOWN_HEADING, "").replace(SPACES, " ") }
                .filter { it.isNotEmpty() }
                .fold(StringBuilder()) { out, line ->
                    when {
                        out.isEmpty() -> out.append(line)
                        LIST_ITEM.containsMatchIn(line) -> out.append('\n').append(line)
                        else -> out.append(' ').append(line)
                    }
                }
                .toString()
        }
        .filter { it.isNotEmpty() }
        .joinToString("\n\n")

/** Title of a licence text in the list and on its own page. */
@StringRes
fun LicenseDocument.titleRes(): Int = when (this) {
    LicenseDocument.Gpl -> R.string.license_doc_gpl
    LicenseDocument.SupplementalTerms -> R.string.license_doc_supplemental
    LicenseDocument.StoreException -> R.string.license_doc_store
    LicenseDocument.ThirdPartyNotices -> R.string.license_doc_third_party
}

/**
 * The licence texts bundled with the app (GPL-3.0, the additional terms under
 * section 7, the app-store permission and the third-party notices): a list,
 * and each text on its own page. Opened with [initialDocument], the screen
 * shows that text and goes straight back from it. [openAsset] defaults to the
 * app's assets.
 */
@Composable
fun LicenseScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialDocument: LicenseDocument? = null,
    openAsset: AssetOpener? = null,
) {
    var selected by rememberSaveable { mutableStateOf(initialDocument) }
    val assets = LocalContext.current.assets
    val opener: AssetOpener = openAsset ?: { path -> assets.open(path) }

    val document = selected
    if (document == null) {
        BackHandler(onBack = onBack)
        LicenseList(onBack = onBack, onSelect = { selected = it }, modifier = modifier)
    } else {
        val back = if (initialDocument != null) onBack else ({ selected = null })
        BackHandler(onBack = back)
        LicenseText(document = document, open = opener, onBack = back, modifier = modifier)
    }
}

@Composable
private fun LicenseList(
    onBack: () -> Unit,
    onSelect: (LicenseDocument) -> Unit,
    modifier: Modifier,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomBarInset()),
        ) {
            BackNavStrip(title = stringResource(R.string.settings_license), onBack = onBack)
            Box(Modifier.padding(horizontal = Spacing.l)) {
                SettingsGroup(title = stringResource(R.string.license_texts_header)) {
                    LicenseDocument.entries.forEachIndexed { index, document ->
                        if (index > 0) RowDivider()
                        SettingsActionRow(
                            icon = Icons.AutoMirrored.Filled.Article,
                            title = stringResource(document.titleRes()),
                            subtitle = document.fileName,
                            onClick = { onSelect(document) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xxl))
        }
    }
}

@Composable
private fun LicenseText(
    document: LicenseDocument,
    open: AssetOpener,
    onBack: () -> Unit,
    modifier: Modifier,
) {
    val colors = studAppColors()
    // Empty while loading, null when the text cannot be read.
    val text by produceState<String?>(initialValue = "", document) {
        value = withContext(Dispatchers.IO) { readLicenseText(document, open) }
    }
    StudAppPageBackground(modifier = modifier) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomBarInset()),
        ) {
            BackNavStrip(title = stringResource(document.titleRes()), onBack = onBack)
            WidgetCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.l, vertical = Spacing.xs),
            ) {
                // Columns stay aligned: a table scrolls sideways instead of wrapping.
                val sideways = if (document.tabular && text != null) {
                    Modifier.horizontalScroll(rememberScrollState())
                } else {
                    Modifier
                }
                Text(
                    text = text ?: stringResource(R.string.license_text_unavailable),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = colors.onBackground,
                    softWrap = !document.tabular,
                    modifier = sideways,
                )
            }
            Spacer(Modifier.height(Spacing.xxl))
        }
    }
}
