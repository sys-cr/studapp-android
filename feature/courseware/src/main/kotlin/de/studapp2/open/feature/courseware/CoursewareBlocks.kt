// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import de.studapp2.open.ui.components.StudAppFileTypeIcon
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** One block, natively where the app can, otherwise as a row into the web. */
@Composable
fun CoursewareBlockView(block: CoursewareBlock, handlers: BlockHandlers, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("courseware.block.${block.type}")) {
        when (block) {
            is CoursewareBlock.Text -> CoursewareTextBlock(block, handlers)
            is CoursewareBlock.Headline -> HeadlineBlock(block, handlers)
            is CoursewareBlock.InternalLink -> InternalLinkBlock(block, handlers)
            is CoursewareBlock.WebLink -> WebLinkBlock(block, handlers.openExternal)
            is CoursewareBlock.File -> FileBlock(block, handlers.openFile)
            is CoursewareBlock.KeyPoint -> KeyPointBlock(block)
            is CoursewareBlock.Code -> CodeBlock(block)
            is CoursewareBlock.Date -> CoursewareDateBlock(block)
            else -> StructureBlock(block, handlers)
        }
    }
}

/** The blocks that list things or lead elsewhere. */
@Composable
private fun StructureBlock(block: CoursewareBlock, handlers: BlockHandlers) {
    when (block) {
        is CoursewareBlock.Typewriter -> TypewriterBlock(block)
        is CoursewareBlock.TableOfContents -> TableOfContentsBlock(block, handlers)
        is CoursewareBlock.Timeline -> TimelineBlock(block)
        is CoursewareBlock.Folder -> FolderBlock(block, handlers.openFile)
        is CoursewareBlock.Confirm -> ConfirmBlock(block, handlers.openWeb)
        is CoursewareBlock.Blubber -> BlubberBlock(block, handlers)
        else -> PictureBlock(block, handlers)
    }
}

/** The blocks that show pictures or data in their own way. */
@Composable
private fun PictureBlock(block: CoursewareBlock, handlers: BlockHandlers) {
    when (block) {
        is CoursewareBlock.Chart -> ChartBlock(block)
        is CoursewareBlock.Gallery -> GalleryBlock(block, handlers)
        is CoursewareBlock.DialogCards -> DialogCardsBlock(block, handlers)
        is CoursewareBlock.Comparison -> ComparisonBlock(block, handlers)
        is CoursewareBlock.ImageMap -> ImageMapBlock(block, handlers)
        is CoursewareBlock.Canvas -> CanvasBlock(block, handlers)
        else -> FallbackRow(blockName(block), reason = FallbackReason.Unsupported, onOpen = handlers.openWeb)
    }
}

/** The block's own title, else the name of its type. */
@Composable
internal fun blockName(block: CoursewareBlock): String = block.title.ifEmpty { blockTypeName(block.type) }

/** Translated names of block types for rows without a title. */
@Composable
internal fun blockTypeName(type: String): String = stringResource(
    when (type) {
        "gallery" -> R.string.courseware_type_gallery
        "chart" -> R.string.courseware_type_chart
        "lti" -> R.string.courseware_type_lti
        "canvas" -> R.string.courseware_type_canvas
        "confirm" -> R.string.courseware_type_confirm
        else -> R.string.courseware_type_other
    },
)

@Composable
private fun InternalLinkBlock(block: CoursewareBlock.InternalLink, handlers: BlockHandlers) {
    val label = block.label.ifEmpty { handlers.tree?.element(block.targetId)?.title ?: block.title }
    // Only targets in the loaded tree open in the app; anything else is the web's.
    if (handlers.tree?.contains(block.targetId) == true) {
        CoursewareFileRow(label, "", Icons.Outlined.SubdirectoryArrowRight) {
            handlers.openPage(block.targetId)
        }
    } else {
        FallbackRow(label, onOpen = handlers.openWeb)
    }
}

/** The host (or the whole address of an unsafe link), after the provider of an embed. */
internal fun webLinkSubtitle(block: CoursewareBlock.WebLink, shown: String): String =
    block.provider
        ?.takeIf { it.isNotEmpty() && block.kind == CoursewareWebKind.Embed }
        ?.let { "$it · $shown" }
        ?: shown

/** External target: title and host; opens only when safe (https without credentials), else text only. */
@Composable
private fun WebLinkBlock(block: CoursewareBlock.WebLink, openExternal: (String) -> Unit) {
    val colors = studAppColors()
    val safe = ExternalLinkSanitizer.isSafe(block.url)
    val host = ExternalLinkSanitizer.hostOf(block.url)
    val label = block.label.ifEmpty { host ?: block.title }
    val subtitle = webLinkSubtitle(block, if (safe) host ?: block.url else block.url)
    val open = if (safe) {
        Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.courseware_opens_browser)) {
            openExternal(block.url)
        }
    } else {
        Modifier
    }
    StudAppRimSurface(Modifier.fillMaxWidth().then(open).semantics(mergeDescendants = true) {}) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = HitTarget.minimum).padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Icon(
                Icons.Outlined.Link,
                contentDescription = null,
                tint = if (safe) colors.accentOnSoft else colors.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    label,
                    style = CoursewareType.body,
                    fontWeight = FontWeight.SemiBold,
                    color = if (safe) systemBlue() else colors.onBackground,
                )
                Text(subtitle, style = CoursewareType.footnote, color = colors.onSurfaceVariant, maxLines = 2)
            }
            if (safe) {
                Icon(
                    Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = colors.accentOnSoft,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun FileBlock(block: CoursewareBlock.File, openFile: (String, CoursewareFileKind?) -> Unit) {
    val icon = when (block.kind) {
        CoursewareFileKind.Document, CoursewareFileKind.Download -> Icons.Outlined.Description
        CoursewareFileKind.Audio -> Icons.Outlined.PlayCircle
        CoursewareFileKind.Video -> Icons.Outlined.SmartDisplay
    }
    CoursewareFileRow(block.label.ifEmpty { block.title }, block.info, icon) { openFile(block.fileId, block.kind) }
}

/** Monospace in a quiet box that scrolls sideways; the language above it. TalkBack reads it as one piece. */
@Composable
private fun CodeBlock(block: CoursewareBlock.Code) {
    val colors = studAppColors()
    val spoken = stringResource(R.string.courseware_code_a11y, block.language).trim() + ": " + block.content
    Column(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (block.language.isNotEmpty()) {
            Text(
                block.language,
                style = CoursewareType.caption,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurfaceVariant,
            )
        }
        Text(
            block.content,
            style = CoursewareType.body.copy(fontFamily = FontFamily.Monospace),
            color = colors.onBackground,
            softWrap = false,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.backgroundSecondary, RoundedCornerShape(BUTTON_RADIUS))
                .horizontalScroll(rememberScrollState())
                .padding(Spacing.m),
        )
    }
}

@Composable
private fun TableOfContentsBlock(block: CoursewareBlock.TableOfContents, handlers: BlockHandlers) {
    val children = handlers.currentElementId?.let { handlers.tree?.childrenOf(it) }.orEmpty()
    if (children.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        val heading = block.heading.ifEmpty { block.title }
        if (heading.isNotEmpty()) {
            Text(
                heading,
                style = CoursewareType.headline,
                color = studAppColors().onBackground,
                modifier = Modifier.semantics { heading() },
            )
        }
        CoursewarePageList(children, handlers.openPage)
    }
}

/** The folder's name over its files, each with its type icon and size, in one card. */
@Composable
private fun FolderBlock(block: CoursewareBlock.Folder, openFile: (String, CoursewareFileKind?) -> Unit) {
    val context = LocalContext.current
    val colors = studAppColors()
    val hint = stringResource(R.string.courseware_file_hint)
    StudAppRimSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(
                Modifier.semantics(mergeDescendants = true) { heading() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(
                    Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = colors.onBackground,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    block.heading.ifEmpty { block.title },
                    style = CoursewareType.headline,
                    color = colors.onBackground,
                )
            }
            if (block.files.isEmpty()) {
                Text(
                    stringResource(R.string.courseware_folder_empty),
                    style = CoursewareType.subheadline,
                    color = colors.onSurfaceVariant,
                )
            }
            block.files.forEach { file ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = HitTarget.minimum)
                        .clickable(role = Role.Button, onClickLabel = hint) { openFile(file.id, null) }
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                ) {
                    StudAppFileTypeIcon(file.mimeType ?: "application/octet-stream")
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(file.name, style = CoursewareType.body, color = colors.onBackground)
                        file.size?.let {
                            Text(
                                Formatter.formatShortFileSize(context, it),
                                style = CoursewareType.footnote,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The statement as text in the confirm row; confirming writes progress, so it opens the web. */
@Composable
private fun ConfirmBlock(block: CoursewareBlock.Confirm, openWeb: () -> Unit) {
    FallbackRow(
        name = block.title.ifEmpty { blockTypeName(block.type) },
        text = block.text,
        reason = FallbackReason.Confirm,
        onOpen = openWeb,
    )
}

@Composable
private fun BlubberBlock(block: CoursewareBlock.Blubber, handlers: BlockHandlers) {
    val open = handlers.openBlubber
    val thread = block.threadId
    if (open != null && thread != null) {
        val title = block.title.ifEmpty { stringResource(R.string.courseware_blubber_open) }
        CoursewareFileRow(title, "", Icons.Outlined.Forum) { open(thread) }
    } else {
        FallbackRow(blockName(block), onOpen = handlers.openWeb)
    }
}

@Composable
internal fun BodyText(text: String) {
    Text(text, style = CoursewareType.body, color = studAppColors().onBackground)
}

/** A tappable card: file, media, internal link, discussion; its symbol, title, detail and a chevron. */
@Composable
internal fun CoursewareFileRow(title: String, detail: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = studAppColors()
    StudAppRimSurface(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
    ) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = HitTarget.minimum).padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.accentOnSoft,
                modifier = Modifier.width(ROW_ICON_WIDTH).size(24.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = CoursewareType.body, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                if (detail.isNotEmpty()) {
                    Text(detail, style = CoursewareType.footnote, color = colors.onSurfaceVariant)
                }
            }
            RowChevron()
        }
    }
}

private val ROW_ICON_WIDTH = 28.dp

private val OPEN_WEB = R.string.courseware_open_in_browser

/** Why a block shows as a row into the web; it picks the symbol and the call to action. */
enum class FallbackReason { Unsupported, Confirm, MoreContent }

/**
 * A row for content the app does not show: its name, an optional text, a
 * symbol and "Open in browser" (or "Confirm in the browser"). It opens
 * exactly this page in the web.
 */
@Composable
fun FallbackRow(
    name: String,
    modifier: Modifier = Modifier,
    text: String = "",
    reason: FallbackReason = FallbackReason.Unsupported,
    onOpen: () -> Unit,
) {
    val colors = studAppColors()
    val label = stringResource(R.string.courseware_fallback_a11y, name) + if (text.isEmpty()) "" else ", $text"
    val hint = stringResource(R.string.courseware_opens_browser)
    val icon = when (reason) {
        FallbackReason.Confirm -> Icons.Outlined.CheckCircle
        FallbackReason.MoreContent -> Icons.Outlined.MoreHoriz
        FallbackReason.Unsupported -> Icons.Outlined.Explore
    }
    StudAppRimSurface(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                onClick(label = hint) { onOpen().let { true } }
            }
            .testTag("courseware.fallback"),
    ) {
        Row(
            Modifier.fillMaxWidth().defaultMinSize(minHeight = HitTarget.minimum).padding(Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.width(ROW_ICON_WIDTH).size(22.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(name, style = CoursewareType.body, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                if (text.isNotEmpty()) Text(text, style = CoursewareType.subheadline, color = colors.onBackground)
                Text(
                    stringResource(if (reason == FallbackReason.Confirm) R.string.courseware_confirm_web else OPEN_WEB),
                    style = CoursewareType.subheadline,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentOnSoft,
                )
            }
        }
    }
}
