// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.theme.LatoFamily
import de.studapp2.open.ui.theme.studAppColors

/**
 * The Aurora brand mark – a rounded square with a neutral surface fill, a thin
 * Aurora-gradient border, and a bold contrasting "S". Matches the iOS app logo:
 * the gradient lives in the frame, the fill is the surface, and the letter takes
 * the foreground colour (dark on light, light on dark). Used in the main
 * navigation bar.
 */
@Composable
fun StudAppBrandMark(
    modifier: Modifier = Modifier,
    sizeDp: Int = 40,
) {
    val colors = studAppColors()
    val shape = RoundedCornerShape((sizeDp * 0.28f).dp)
    val borderWidth = maxOf(1.5f, sizeDp * 0.06f).dp

    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(shape)
            .background(colors.background)
            .border(width = borderWidth, brush = colors.bandBrush, shape = shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "S",
            color = colors.onBackground,
            fontFamily = LatoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (sizeDp * 0.5f).sp,
            textAlign = TextAlign.Center,
        )
    }
}
