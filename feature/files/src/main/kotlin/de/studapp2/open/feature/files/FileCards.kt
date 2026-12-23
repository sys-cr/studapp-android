// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.ui.components.StudAppFileTypeIcon
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** Width of the colour stripe on the leading edge of a file card at the Files root. */
internal val FileCardStripe = 8.dp

/** iOS `StudAppFont.footnote`: the second line of a row. */
@Composable
internal fun footnoteStyle(): TextStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp)

/** iOS `StudAppFont.body`: the first line of a row. */
@Composable
internal fun rowTitleStyle(): TextStyle = MaterialTheme.typography.bodyLarge

/** Section and block heading in subheadline semibold, secondary colour. */
@Composable
internal fun FilesSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = studAppColors().onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics { heading() },
    )
}

/** The card surface of every Files row: 12 dp corners, hairline and a soft drop. */
@Composable
internal fun FilesCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    WidgetCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = Radius.listRow,
        contentPadding = PaddingValues(0.dp),
        shadowElevation = 2.dp,
        content = content,
    )
}

/**
 * A file as a card: type icon, name, optional upload time and size, and on the
 * trailing edge the download glyph or, for a file the server keeps back, a lock.
 * A tap opens the file; touching and holding offers saving it to Downloads, as
 * the context menu on iOS does. A file that cannot be downloaded takes no tap.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FileCard(
    file: FileRef,
    onOpen: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
    stripe: Color? = null,
    showDate: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    val openLabel = stringResource(R.string.files_open_file)
    val saveLabel = stringResource(R.string.files_save)
    val interaction = if (file.isDownloadable) {
        Modifier
            .combinedClickable(
                onClickLabel = openLabel,
                role = Role.Button,
                onLongClickLabel = saveLabel,
                onLongClick = { menu = true },
                onClick = onOpen,
            )
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(saveLabel) {
                        onSave()
                        true
                    },
                )
            }
    } else {
        Modifier
    }
    Box(modifier) {
        FilesCard(Modifier.then(interaction)) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                if (stripe != null) {
                    Box(Modifier.width(FileCardStripe).fillMaxHeight().background(stripe))
                }
                FileRowContent(
                    file = file,
                    showDate = showDate,
                    modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s + 2.dp),
                )
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(saveLabel) },
                leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                onClick = {
                    menu = false
                    onSave()
                },
            )
        }
    }
}

/** Icon, name, meta line and status glyph of a file, mirroring the iOS file rows. */
@Composable
private fun FileRowContent(file: FileRef, showDate: Boolean, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    val size = Formatter.formatShortFileSize(LocalContext.current, file.size)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        modifier = modifier.fillMaxWidth().heightIn(min = HitTarget.minimum),
    ) {
        StudAppFileTypeIcon(mimeType = file.mimeType ?: GENERIC_FILE_MIME)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(
                text = file.name,
                style = rowTitleStyle(),
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (showDate) {
                    StudAppRelativeTimestamp(epochSeconds = file.mkdate, modifier = Modifier.alignByBaseline())
                }
                Text(
                    size,
                    style = footnoteStyle(),
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        if (file.isDownloadable) {
            Icon(
                Icons.Outlined.ArrowCircleDown,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(22.dp),
            )
        } else {
            // Status never by colour alone: the lock carries the state for TalkBack too.
            Icon(
                Icons.Default.Lock,
                contentDescription = stringResource(R.string.files_not_downloadable),
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/**
 * A folder as a card: the brand tile, its name and a chevron. A folder the
 * person may not open shows a muted glyph and "No access" and takes no tap.
 */
@Composable
internal fun FolderCard(folder: Folder, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    val locked = !folder.isReadable
    val openLabel = stringResource(de.studapp2.open.ui.R.string.ui_a11y_open_folder)
    val interaction = if (locked) {
        Modifier
    } else {
        Modifier.combinedClickableCompat(openLabel, onClick)
    }
    FilesCard(modifier.then(interaction)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HitTarget.minimum)
                .padding(horizontal = Spacing.m, vertical = Spacing.s + 2.dp),
        ) {
            if (locked) {
                Icon(
                    Icons.Default.FolderOff,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.width(32.dp).size(24.dp),
                )
            } else {
                StudAppIconTile(source = StudAppIconTileSource.StudApp(StudAppSymbol.FolderFull))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = folder.displayName,
                    style = rowTitleStyle(),
                    fontWeight = FontWeight.Medium,
                    color = colors.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (locked) {
                    Text(
                        stringResource(R.string.files_folder_locked),
                        style = footnoteStyle(),
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            if (!locked) RowChevron()
        }
    }
}

/** The small trailing chevron of a row that opens something. */
@Composable
internal fun RowChevron(modifier: Modifier = Modifier) {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = studAppColors().onSurfaceVariant.copy(alpha = 0.6f),
        modifier = modifier.size(20.dp),
    )
}

/** A plain button-role click with an announced label. */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.combinedClickableCompat(label: String, onClick: () -> Unit): Modifier =
    combinedClickable(onClickLabel = label, role = Role.Button, onClick = onClick)

/** Arc shown by a spinner that must hold still (previews, snapshots). */
internal const val STILL_PROGRESS = 0.75f

internal const val GENERIC_FILE_MIME = "application/octet-stream"

/** Vertical room between two cards of one section. */
internal val CardGap = Spacing.s

/** Spacer of [CardGap]. */
@Composable
internal fun CardGapSpacer() = Spacer(Modifier.height(CardGap))
