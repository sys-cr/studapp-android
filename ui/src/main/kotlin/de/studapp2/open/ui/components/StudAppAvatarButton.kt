// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.studAppColors

/**
 * The user's profile picture as a button; the initials on the accent fill
 * stand in while it loads and when there is none. [imageUrl] must already be
 * cleared for the institution's own host – a picture from elsewhere would tell
 * a third party when the app was opened.
 */
@Composable
fun StudAppAvatarButton(
    initials: String,
    imageUrl: String?,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    Box(
        modifier
            .size(HitTarget.minimum)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                this.contentDescription = contentDescription
                role = Role.Button
                onClick {
                    onClick()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val bubble = Modifier.size(38.dp).clip(CircleShape)
        val fallback: @Composable () -> Unit = {
            Box(bubble.background(colors.accent), contentAlignment = Alignment.Center) {
                // The circle keeps its size, so the initials do too; the button's
                // label carries the meaning.
                Text(
                    initials.take(2),
                    color = Color.White,
                    fontSize = with(LocalDensity.current) { 15.dp.toSp() },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        if (imageUrl == null) {
            fallback()
        } else {
            SubcomposeAsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = bubble,
                loading = { fallback() },
                error = { fallback() },
            )
        }
    }
}
