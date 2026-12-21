// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.hyphenated
import de.studapp2.open.ui.theme.studAppColors

/**
 * One session in a list: day (unless it is today) and time, a stripe in the
 * course tone, then title, the cancelled mark when it applies, and the place.
 * [leadingWidth] is the least width of the day-and-time column; rows of one
 * list share it (see [rememberSessionLeadingWidth]) so their stripes line up.
 */
@Composable
fun StudAppSessionRow(
    day: String?,
    time: String,
    title: String,
    place: String?,
    tone: Color,
    cancelled: Boolean,
    modifier: Modifier = Modifier,
    leadingWidth: Dp = Dp.Unspecified,
) {
    val colors = studAppColors()
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}) {
        Column(Modifier.widthIn(min = leadingWidth)) {
            if (day != null) {
                Text(day, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text(
                time,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
            )
        }
        Box(
            Modifier.padding(horizontal = Spacing.m).width(4.dp).fillMaxHeight()
                .clip(RoundedCornerShape(2.dp)).background(tone),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.hyphenated(), color = colors.onBackground)
            if (cancelled) StudAppCancelledMark()
            place?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        }
    }
}

/**
 * Width of the day-and-time column that fits every one of [entries]
 * (day, time), so the stripe and the text start at the same place in each row.
 */
@Composable
fun rememberSessionLeadingWidth(entries: List<Pair<String?, String>>): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val dayStyle = MaterialTheme.typography.bodySmall
    val timeStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
    return remember(entries, dayStyle, timeStyle, density) {
        val widest = entries.maxOfOrNull { (day, time) ->
            maxOf(
                day?.let { measurer.measure(it, dayStyle).size.width } ?: 0,
                measurer.measure(time, timeStyle).size.width,
            )
        } ?: 0
        with(density) { widest.toDp() }
    }
}
