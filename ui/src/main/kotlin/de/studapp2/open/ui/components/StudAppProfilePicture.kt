// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import de.studapp2.open.ui.theme.studAppColors

/**
 * The user's profile picture in a circle of [size]; the initials on the accent
 * fill stand in while it loads and when there is none. [imageUrl] must already
 * be cleared for the institution's own host. Decorative: the caller names it.
 */
@Composable
fun StudAppProfilePicture(
    initials: String,
    imageUrl: String?,
    size: Dp,
    initialsStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val circle = modifier.size(size).clip(CircleShape).clearAndSetSemantics {}
    val fallback: @Composable () -> Unit = {
        Box(circle.background(colors.accent), contentAlignment = Alignment.Center) {
            Text(initials.take(2), color = Color.White, style = initialsStyle, maxLines = 1)
        }
    }
    if (imageUrl == null) {
        fallback()
    } else {
        SubcomposeAsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // A hairline keeps a light picture apart from the page, as on iOS.
            modifier = circle.border(0.5.dp, colors.onBackground.copy(alpha = 0.12f), CircleShape),
            loading = { fallback() },
            error = { fallback() },
        )
    }
}
