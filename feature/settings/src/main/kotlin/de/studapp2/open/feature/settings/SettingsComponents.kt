// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.StudAppSectionHeading
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** Minimum height of the header of a settings page, as on iOS. */
private val NAV_BAR_MIN_HEIGHT = 64.dp

/** Size of the small trailing glyphs (chevron, "opens elsewhere"), iOS 13 pt. */
private val TRAILING_GLYPH = 16.dp

/** Gap between a row's title and its summary, iOS 2 pt. */
private val TITLE_SUMMARY_GAP = 2.dp

/**
 * Header of a page pushed from the settings, as the iOS pushed header: a back
 * button named after the screen it returns to on the leading edge and the
 * title centred in 20 sp regular.
 */
@Composable
fun SettingsNavBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    backTitle: String = stringResource(R.string.settings_title),
) {
    val colors = studAppColors()
    val large = isLargeTextScale()
    CenteredBar(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .defaultMinSize(minHeight = NAV_BAR_MIN_HEIGHT)
            .padding(horizontal = Spacing.s, vertical = Spacing.s),
        leading = {
            StudAppBackButton(
                title = backTitle,
                contentDescription = stringResource(R.string.settings_back_to, backTitle),
                onClick = onBack,
            )
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 20.sp,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
                maxLines = if (large) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
        },
    )
}

/**
 * Leading view at the edge and the title centred on the whole width; a title
 * too long for that takes the room beside the leading view instead.
 */
@Composable
private fun CenteredBar(
    leading: @Composable () -> Unit,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(leading, title), modifier = modifier) { (leadingM, titleM), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val width = constraints.maxWidth
        val leadingP = leadingM.map { it.measure(loose.copy(maxWidth = width / 2)) }
        val leadingWidth = leadingP.sumOf { it.width }
        val centred = (width - 2 * leadingWidth).coerceAtLeast(0)
        val fits = titleM.all { it.maxIntrinsicWidth(constraints.maxHeight) <= centred }
        val titleWidth = if (fits) centred else (width - leadingWidth).coerceAtLeast(0)
        val titleP = titleM.map { it.measure(loose.copy(maxWidth = titleWidth)) }
        val height = maxOf((leadingP + titleP).maxOfOrNull { it.height } ?: 0, constraints.minHeight)
        layout(width, height) {
            leadingP.forEach { it.placeRelative(0, (height - it.height) / 2) }
            titleP.forEach {
                val x = if (fits) (width - it.width) / 2 else leadingWidth
                it.placeRelative(x, (height - it.height) / 2)
            }
        }
    }
}

/**
 * A settings group: quiet heading (left out when [title] is `null`), rows in
 * a surface with the scheme's rim, an optional note below in caption size.
 */
@Composable
internal fun SettingsGroup(
    title: String?,
    footer: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        title?.let { StudAppSectionHeading(it) }
        StudAppRimSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs)) { content() }
        }
        footer?.let { SettingsNote(it) }
    }
}

/** Note under a group or a block, iOS caption in the secondary colour. */
@Composable
internal fun SettingsNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = studAppColors().onSurfaceVariant,
        modifier = modifier.padding(horizontal = Spacing.xs),
    )
}

/** Title in body size with an optional summary in footnote size below it. */
@Composable
private fun TitleAndSummary(
    title: String,
    summary: String?,
    modifier: Modifier = Modifier,
    titleColor: Color = studAppColors().onBackground,
    summaryColor: Color = studAppColors().onSurfaceVariant,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(TITLE_SUMMARY_GAP)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
        if (summary != null) {
            Text(summary, style = MaterialTheme.typography.labelMedium, color = summaryColor)
        }
    }
}

@Composable
internal fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val alpha = if (enabled) 1f else 0.4f
    // The whole row is the switch, so TalkBack reads its label with it.
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = HitTarget.minimum)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TitleAndSummary(
            title = title,
            summary = subtitle,
            titleColor = colors.onBackground.copy(alpha = alpha),
            summaryColor = colors.onSurfaceVariant.copy(alpha = alpha),
            modifier = Modifier.weight(1f).padding(end = Spacing.s),
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.accent),
        )
    }
}

/** What a [SettingsLinkRow] shows on its trailing edge. */
internal enum class RowTrailing {
    /** Leads to another page. */
    Chevron,

    /** Opens outside the app (browser, system settings). */
    External,

    /** Runs an action in place. */
    None,
}

/**
 * A row of a settings group, as iOS `StudAppSettingsLinkLabel`: the symbol in
 * a tinted tile (none when [icon] is `null`), title and summary, the trailing mark. While [busy] a spinner
 * stands in for the tile; [progress] adds a bar under the summary.
 */
@Composable
internal fun SettingsLinkRow(
    icon: ImageVector?,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: RowTrailing = RowTrailing.Chevron,
    busy: Boolean = false,
    enabled: Boolean = true,
    /** Determinate progress shown as a bar under the subtitle, from 0 to 1; `null` shows none. */
    progress: Float? = null,
) {
    val colors = studAppColors()
    Row(
        modifier
            .fillMaxWidth()
            .clickable(
                enabled = enabled,
                onClickLabel = stringResource(UiR.string.ui_a11y_open),
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = HitTarget.minimum)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (icon == null) Spacing.s else Spacing.m),
    ) {
        if (busy) {
            Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.accent)
            }
        } else if (icon != null) {
            StudAppIconTile(StudAppIconTileSource.Vector(icon))
        }
        Column(Modifier.weight(1f)) {
            TitleAndSummary(title, subtitle)
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = colors.accent,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs).testTag("settings.row.progress"),
                )
            }
        }
        TrailingMark(trailing)
    }
}

@Composable
internal fun TrailingMark(trailing: RowTrailing) {
    val tint = studAppColors().onSurfaceVariant
    when (trailing) {
        RowTrailing.Chevron -> Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(TRAILING_GLYPH + 4.dp),
        )
        RowTrailing.External -> Icon(
            Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(TRAILING_GLYPH),
        )
        RowTrailing.None -> Unit
    }
}

/**
 * A row that names its target in the accent colour with the "opens elsewhere"
 * mark, as iOS `SystemSettingsLinkRow`; greyed while not [enabled].
 */
@Composable
internal fun OpenElsewhereRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = studAppColors()
    Row(
        modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = HitTarget.minimum)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) colors.accent else colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TrailingMark(RowTrailing.External)
    }
}

/**
 * Destructive action of a group (sign out, delete all data): the bare glyph
 * and the label in the danger colour, no trailing mark; a spinner while [busy].
 */
@Composable
internal fun SettingsDangerRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    enabled: Boolean = true,
) {
    val color = studAppColors().dangerOnSurface
    Row(
        modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = HitTarget.minimum),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = color)
        } else {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        }
        Text(title, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

/**
 * Label with a value on the trailing edge (version, current language,
 * permission state). [emphasised] sets the value in footnote semibold, as
 * the iOS value rows of the settings pages; otherwise it is body size.
 */
@Composable
internal fun SettingsValueRow(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    emphasised: Boolean = false,
) {
    val colors = studAppColors()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = HitTarget.minimum)
            .padding(vertical = if (emphasised) Spacing.xs else 0.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        TitleAndSummary(title, subtitle, Modifier.weight(1f))
        Text(
            value,
            style = if (emphasised) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = if (emphasised) FontWeight.SemiBold else FontWeight.Normal,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

/**
 * Label with the chosen option on the trailing edge that opens a menu of the
 * options, as an iOS menu picker. At large text sizes the choice sits below
 * the label.
 */
@Composable
internal fun <T> MenuPickerRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    var open by remember { mutableStateOf(false) }
    val chosen = options.firstOrNull { it.first == selected }?.second.orEmpty()
    val picker: @Composable () -> Unit = {
        Box {
            TextButton(onClick = { open = true }, modifier = Modifier.testTag("settings.picker.button")) {
                Text(chosen, style = MaterialTheme.typography.bodyLarge, color = colors.accentOnSoft)
                Spacer(Modifier.width(Spacing.xxs))
                Icon(
                    Icons.Outlined.UnfoldMore,
                    contentDescription = null,
                    tint = colors.accentOnSoft,
                    modifier = Modifier.size(TRAILING_GLYPH),
                )
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = {
                            open = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    }
    if (isLargeTextScale()) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
            picker()
        }
    } else {
        Row(
            modifier.fillMaxWidth().heightIn(min = HitTarget.minimum),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onBackground,
                modifier = Modifier.weight(1f),
            )
            picker()
        }
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = studAppColors()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = colors.dangerOnSurface)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_cancel))
            }
        },
    )
}

/** Hairline between two rows of a group, as iOS `StudAppSettingsDivider`. */
@Composable
internal fun RowDivider() {
    val colors = studAppColors()
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xxs)
            .height(0.5.dp)
            .background(colors.separator),
    )
}
