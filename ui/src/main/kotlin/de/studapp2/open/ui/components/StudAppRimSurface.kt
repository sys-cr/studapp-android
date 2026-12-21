// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.rememberHighContrast
import de.studapp2.open.ui.theme.studAppColors

/**
 * Card surface with a thin rim in the colour scheme's band – the frame of
 * blocks and tiles. The surface stays calm and the brand shows at the edge.
 * With high contrast the rim becomes a solid line.
 *
 * @param strong A fuller rim for the one block that leads a screen.
 */
@Composable
fun StudAppRimSurface(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    shape: Shape = RoundedCornerShape(Radius.card),
    content: @Composable () -> Unit,
) {
    val colors = studAppColors()
    val highContrast = rememberHighContrast()
    Box(modifier.clip(shape).background(colors.backgroundSecondary, shape)) {
        content()
        val rim = if (highContrast) {
            Modifier.border(1.5.dp, colors.onBackground.copy(alpha = 0.6f), shape)
        } else {
            Modifier
                .alpha(if (strong) 1f else RIM_ALPHA)
                .border(if (strong) 1.5.dp else 1.dp, colors.bandBrush, shape)
        }
        Box(Modifier.matchParentSize().then(rim))
    }
}

private const val RIM_ALPHA = 0.55f
