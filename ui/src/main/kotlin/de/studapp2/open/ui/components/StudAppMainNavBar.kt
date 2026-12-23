// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.R
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Compact top bar of the tab roots, as on iOS: the title centred in 17 sp
 * bold, an optional leading view (the profile picture, the brand mark) and
 * the actions on the trailing edge. At least 48 dp high; large fonts let it
 * grow. Sits over a StudAppPageBackground so the wash shimmers behind it.
 *
 * @param leading when non-null, shown on the leading edge instead of the brand mark.
 * @param onSettings when non-null, a settings gear is shown on the trailing edge
 *   (mirrors the iOS per-tab action menu's "Einstellungen" entry).
 * @param titleWeight bold for a main view; a sub-view (iOS `.sub`, such as a
 *   folder level) passes a regular weight.
 */
@Composable
fun StudAppMainNavBar(
    title: String,
    modifier: Modifier = Modifier,
    showBrandMark: Boolean = false,
    onSettings: (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    titleWeight: FontWeight = FontWeight.Bold,
) {
    val colors = studAppColors()
    Column(modifier = modifier.fillMaxWidth().statusBarsPadding()) {
        CenteredTitleRow(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HitTarget.minimum)
                .padding(horizontal = Spacing.s, vertical = Spacing.xs),
            leading = {
                when {
                    leading != null -> leading()
                    showBrandMark -> StudAppBrandMark(sizeDp = 32, modifier = Modifier.padding(start = Spacing.s))
                }
            },
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 17.sp,
                    fontWeight = titleWeight,
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailing?.invoke()
                    if (onSettings != null) {
                        IconButton(onClick = onSettings) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = stringResource(R.string.ui_settings),
                                tint = colors.onBackground,
                            )
                        }
                    }
                }
            },
        )
        // 0.5 dp bottom hairline, matching the iOS nav-bar divider.
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(colors.separator.copy(alpha = 0.25f)),
        )
    }
}

/**
 * Leading and trailing at the edges, the title centred on the whole width:
 * both sides reserve the wider of the two, so the title never sits off centre.
 * A title too long for that takes all the room between the two sides instead.
 */
@Composable
private fun CenteredTitleRow(
    leading: @Composable () -> Unit,
    title: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        contents = listOf(leading, title, trailing),
        modifier = modifier,
    ) { (leadingMeasurables, titleMeasurables, trailingMeasurables), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val leadingPlaceables = leadingMeasurables.map { it.measure(loose) }
        val trailingPlaceables = trailingMeasurables.map { it.measure(loose) }
        val leadingWidth = leadingPlaceables.sumOf { it.width }
        val trailingWidth = trailingPlaceables.sumOf { it.width }
        val width = constraints.maxWidth
        val centredWidth = (width - 2 * maxOf(leadingWidth, trailingWidth)).coerceAtLeast(0)
        val fitsCentred = titleMeasurables.all { it.maxIntrinsicWidth(constraints.maxHeight) <= centredWidth }
        val titleWidth = if (fitsCentred) centredWidth else (width - leadingWidth - trailingWidth).coerceAtLeast(0)
        val titlePlaceables = titleMeasurables.map { it.measure(loose.copy(maxWidth = titleWidth)) }
        val height = (leadingPlaceables + titlePlaceables + trailingPlaceables)
            .maxOfOrNull { it.height }
            .let { maxOf(it ?: 0, constraints.minHeight) }
        layout(width, height) {
            var x = 0
            leadingPlaceables.forEach {
                it.placeRelative(x, (height - it.height) / 2)
                x += it.width
            }
            titlePlaceables.forEach {
                val titleX = if (fitsCentred) (width - it.width) / 2 else leadingWidth + (titleWidth - it.width) / 2
                it.placeRelative(titleX, (height - it.height) / 2)
            }
            var end = width
            trailingPlaceables.asReversed().forEach {
                end -= it.width
                it.placeRelative(end, (height - it.height) / 2)
            }
        }
    }
}
