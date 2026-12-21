// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.hyphenated
import de.studapp2.open.ui.theme.isLargeTextScale
import de.studapp2.open.ui.theme.studAppColors

/**
 * The next session as the head of a block: a short label with the relative
 * start ("in 25 min", "happening now"), the title beside a dot in the course
 * tone, then time and place. The block around it draws the frame.
 */
@Composable
fun StudAppNextUpEntry(
    heading: String,
    whenText: String,
    title: String,
    time: String,
    place: String?,
    tone: Color,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val stacked = isLargeTextScale()
    Column(
        modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        val eyebrow = MaterialTheme.typography.labelMedium
        if (stacked) {
            Text(heading.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
            Text(whenText.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
        } else {
            Row {
                Text(heading.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
                Spacer(Modifier.weight(1f))
                Text(whenText.uppercase(), style = eyebrow, fontWeight = FontWeight.Black, color = colors.accentOnSoft)
            }
        }
        val titleStyle = MaterialTheme.typography.titleLarge
        Row(verticalAlignment = Alignment.Top) {
            FirstLineDot(tone, titleStyle.lineHeight)
            Text(
                title,
                style = titleStyle.hyphenated(),
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
                modifier = Modifier.padding(start = Spacing.s),
            )
        }
        val details = MaterialTheme.typography.bodyMedium
        if (stacked || place == null) {
            Text(time, style = details, color = colors.onSurfaceVariant)
            place?.let { Text(it, style = details, color = colors.onSurfaceVariant) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text(time, style = details, color = colors.onSurfaceVariant)
                Text(place, style = details, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** A 10 dp dot centred on the first line of text with [lineHeight]. */
@Composable
fun FirstLineDot(tone: Color, lineHeight: TextUnit, modifier: Modifier = Modifier) {
    val offset = with(LocalDensity.current) { (lineHeight.toDp() - DOT) / 2 }
    Box(modifier.padding(top = offset.coerceAtLeast(0.dp)).size(DOT).clip(CircleShape).background(tone))
}

private val DOT = 10.dp
