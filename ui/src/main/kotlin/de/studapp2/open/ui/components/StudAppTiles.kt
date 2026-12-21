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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.hyphenated
import de.studapp2.open.ui.theme.studAppColors

/**
 * A destination tile: symbol, name and, on full-width tiles, one line of
 * detail. A [badge] shows a count as text; [marker] a dot for "something new"
 * when there is no count. The caller makes it clickable.
 */
@Composable
fun StudAppTargetTile(
    title: String,
    symbol: StudAppIconTileSource,
    modifier: Modifier = Modifier,
    detail: String? = null,
    badge: String? = null,
    marker: Boolean = false,
) {
    StudAppRimSurface(modifier.fillMaxHeight()) {
        val colors = studAppColors()
        val trailing: @Composable () -> Unit = {
            if (badge != null) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurfaceVariant,
                )
            }
            if (marker) Box(Modifier.size(10.dp).clip(CircleShape).background(colors.accent))
        }
        val inner = Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(Spacing.m)
        if (detail != null) {
            Row(inner, verticalAlignment = Alignment.CenterVertically) {
                StudAppIconTile(symbol)
                Column(Modifier.weight(1f).padding(horizontal = Spacing.m)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                trailing()
            }
        } else {
            Column(inner, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Row(verticalAlignment = Alignment.Top) {
                    StudAppIconTile(symbol)
                    Spacer(Modifier.weight(1f))
                    trailing()
                }
                Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
            }
        }
    }
}

/**
 * A course as a destination tile in its course tone; lettering is black or
 * white, whichever reads on the tone. The caller makes it clickable.
 */
@Composable
fun StudAppCourseTile(
    title: String,
    tone: Color,
    modifier: Modifier = Modifier,
    detail: String? = null,
) {
    val lettering = studAppColors().onCourseTone(tone)
    Column(
        modifier
            .fillMaxHeight()
            .defaultMinSize(minHeight = 76.dp)
            .clip(RoundedCornerShape(Radius.card))
            .background(tone)
            .padding(Spacing.m),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall.hyphenated(),
            fontWeight = FontWeight.Bold,
            color = lettering,
        )
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = lettering)
    }
}
