// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.CoursewareWebKind
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** One block, natively where the app can, otherwise as a row into the web. */
@Composable
fun CoursewareBlockView(block: CoursewareBlock, handlers: BlockHandlers, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("courseware.block.${block.type}")) {
        when (block) {
            is CoursewareBlock.Text -> CoursewareTextBlock(block, handlers)
            is CoursewareBlock.Headline -> HeadlineBlock(block)
            is CoursewareBlock.InternalLink -> InternalLinkBlock(block, handlers)
            is CoursewareBlock.WebLink -> WebLinkBlock(block, handlers.openExternal)
            is CoursewareBlock.File -> FileBlock(block, handlers.openFile)
            is CoursewareBlock.KeyPoint -> KeyPointBlock(block.text)
            is CoursewareBlock.Code -> CodeBlock(block)
            is CoursewareBlock.Date -> DateBlock(block)
            else -> StructureBlock(block, handlers)
        }
    }
}

/** The blocks that list things or lead elsewhere. */
@Composable
private fun StructureBlock(block: CoursewareBlock, handlers: BlockHandlers) {
    when (block) {
        is CoursewareBlock.Typewriter -> BodyText(block.text)
        is CoursewareBlock.TableOfContents -> TableOfContentsBlock(block, handlers)
        is CoursewareBlock.Timeline -> TimelineBlock(block)
        is CoursewareBlock.Folder -> FolderBlock(block, handlers.openFile)
        is CoursewareBlock.Confirm -> ConfirmBlock(block, handlers.openWeb)
        is CoursewareBlock.Blubber -> BlubberBlock(block, handlers)
        else -> FallbackRow(block.title.ifEmpty { block.type }, onOpen = handlers.openWeb)
    }
}

@Composable
private fun HeadlineBlock(block: CoursewareBlock.Headline) {
    val colors = studAppColors()
    Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
        if (block.heading.isNotEmpty()) {
            Text(
                block.heading,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
        }
        if (block.subtitle.isNotEmpty()) {
            Text(block.subtitle, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
        }
        if (block.secondSubtitle.isNotEmpty()) {
            Text(block.secondSubtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun InternalLinkBlock(block: CoursewareBlock.InternalLink, handlers: BlockHandlers) {
    val label = block.label.ifEmpty { handlers.tree?.element(block.targetId)?.title ?: block.title }
    // Only targets in the loaded tree open in the app; anything else is the web's.
    if (handlers.tree?.contains(block.targetId) == true) {
        ActionRow(Icons.Outlined.Link, label, stringResource(R.string.courseware_internal_link)) {
            handlers.openPage(block.targetId)
        }
    } else {
        FallbackRow(label, onOpen = handlers.openWeb)
    }
}

@Composable
private fun WebLinkBlock(block: CoursewareBlock.WebLink, openExternal: (String) -> Unit) {
    val host = ExternalLinkSanitizer.hostOf(block.url)
    val label = block.label.ifEmpty { host ?: block.title }
    val detail = when (block.kind) {
        CoursewareWebKind.Embed -> block.provider?.let {
            stringResource(
                R.string.courseware_embed_provider,
                it,
            )
        } ?: host
        CoursewareWebKind.Audio, CoursewareWebKind.Video -> stringResource(R.string.courseware_media_link)
        else -> host
    }
    // Only https without credentials opens; anything else stays text.
    if (ExternalLinkSanitizer.isSafe(block.url)) {
        ActionRow(Icons.AutoMirrored.Filled.OpenInNew, label, detail.orEmpty()) { openExternal(block.url) }
    } else {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            BodyText(label)
            Text(block.url, style = MaterialTheme.typography.bodySmall, color = studAppColors().onSurfaceVariant)
            Text(
                stringResource(R.string.courseware_link_not_opened),
                style = MaterialTheme.typography.bodySmall,
                color = studAppColors().onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FileBlock(block: CoursewareBlock.File, openFile: (String, CoursewareFileKind?) -> Unit) {
    val (icon, action) = when (block.kind) {
        CoursewareFileKind.Document -> Icons.Outlined.PictureAsPdf to R.string.courseware_file_open
        CoursewareFileKind.Download -> Icons.AutoMirrored.Outlined.InsertDriveFile to R.string.courseware_file_open
        CoursewareFileKind.Audio -> Icons.Outlined.Audiotrack to R.string.courseware_file_play
        CoursewareFileKind.Video -> Icons.Outlined.Movie to R.string.courseware_file_play
    }
    val detail = listOf(block.info, stringResource(action)).filter { it.isNotEmpty() }.joinToString(" · ")
    ActionRow(icon, block.label.ifEmpty { block.title }, detail) { openFile(block.fileId, block.kind) }
}

@Composable
private fun KeyPointBlock(text: String) {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(colors.accentSoft)
            .padding(Spacing.m)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = stringResource(R.string.courseware_key_point),
            tint = colors.accentOnSoft,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
    }
}

@Composable
private fun CodeBlock(block: CoursewareBlock.Code) {
    val colors = studAppColors()
    val spoken = stringResource(R.string.courseware_code_a11y, block.content)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(colors.backgroundSecondary)
            .padding(Spacing.m),
    ) {
        if (block.language.isNotEmpty()) {
            Text(
                stringResource(R.string.courseware_code_language, block.language),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
        }
        // Read out as a whole; scrolled sideways instead of wrapped.
        Text(
            block.content,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = colors.onBackground,
            softWrap = false,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .semantics { contentDescription = spoken },
        )
    }
}

@Composable
private fun DateBlock(block: CoursewareBlock.Date) {
    val format = rememberDateFormat(LocalizedDateFormat.Style.WEEKDAY_DATE_TIME)
    val date = format.formatEpochMillis(block.epochMillis)
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        if (block.countdown) {
            // A static "in 3 days", no running clock.
            val relative = DateUtils.getRelativeTimeSpanString(
                block.epochMillis,
                LocalNowMillis.current(),
                DateUtils.MINUTE_IN_MILLIS,
            ).toString()
            Text(
                relative,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = studAppColors().onBackground,
            )
        }
        BodyText(date)
    }
}

@Composable
private fun TableOfContentsBlock(block: CoursewareBlock.TableOfContents, handlers: BlockHandlers) {
    val children = handlers.currentElementId?.let { handlers.tree?.childrenOf(it) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        val heading = block.heading.ifEmpty { block.title }
        if (heading.isNotEmpty()) BlockHeading(heading)
        children.forEach { child -> PageRow(child) { handlers.openPage(child.id) } }
    }
}

@Composable
private fun TimelineBlock(block: CoursewareBlock.Timeline) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        block.items.forEach { item ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(
                    listOf(item.date, item.time).filter { it.isNotEmpty() }.joinToString(" "),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
                if (item.title.isNotEmpty()) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onBackground,
                    )
                }
                if (item.description.isNotEmpty()) BodyText(item.description)
            }
        }
    }
}

@Composable
private fun FolderBlock(block: CoursewareBlock.Folder, openFile: (String, CoursewareFileKind?) -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        val heading = block.heading.ifEmpty { block.title }
        if (heading.isNotEmpty()) BlockHeading(heading)
        block.files.forEach { file ->
            val size = file.size?.let { Formatter.formatShortFileSize(context, it) }.orEmpty()
            ActionRow(Icons.AutoMirrored.Outlined.InsertDriveFile, file.name, size) { openFile(file.id, null) }
        }
    }
}

@Composable
private fun ConfirmBlock(block: CoursewareBlock.Confirm, openWeb: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (block.text.isNotEmpty()) BodyText(block.text)
        FallbackRow(stringResource(R.string.courseware_confirm_web), onOpen = openWeb)
    }
}

@Composable
private fun BlubberBlock(block: CoursewareBlock.Blubber, handlers: BlockHandlers) {
    val open = handlers.openBlubber
    val thread = block.threadId
    if (open != null && thread != null) {
        ActionRow(Icons.Outlined.Forum, block.title.ifEmpty { stringResource(R.string.courseware_blubber_open) }, "") {
            open(thread)
        }
    } else {
        FallbackRow(block.title.ifEmpty { block.type }, onOpen = handlers.openWeb)
    }
}

@Composable
private fun BlockHeading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = studAppColors().onBackground,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
internal fun BodyText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = studAppColors().onBackground)
}

/** A tappable row with an icon, a title and a detail line. */
@Composable
internal fun ActionRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    val colors = studAppColors()
    val description = listOf(title, detail).filter { it.isNotEmpty() }.joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.listRow))
            .background(colors.backgroundSecondary)
            .defaultMinSize(minHeight = HitTarget.minimum)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick().let { true } }
            }
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.accentOnSoft, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(Spacing.m))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

/**
 * A row for content the app does not show: its name, an icon and "open in
 * browser". It opens exactly this page in the web.
 */
@Composable
fun FallbackRow(name: String, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val colors = studAppColors()
    val label = stringResource(R.string.courseware_fallback_a11y, name)
    val hint = stringResource(R.string.courseware_opens_browser)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.listRow))
            .background(colors.backgroundSecondary)
            .defaultMinSize(minHeight = HitTarget.minimum)
            .clickable(role = Role.Button, onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick(label = hint) { onOpen().let { true } }
            }
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .testTag("courseware.fallback"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = colors.accentOnSoft,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(Spacing.m))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
            Text(
                stringResource(R.string.courseware_open_in_browser),
                style = MaterialTheme.typography.bodySmall,
                color = colors.accentOnSoft,
            )
        }
    }
}
