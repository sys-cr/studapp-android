// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.rememberHighContrast
import de.studapp2.open.ui.theme.studAppColors

/**
 * Frosted "liquid glass" card – the standard surface for widget content on
 * tab-root views, the visual twin of the iOS `WidgetCard` (.ultraThinMaterial).
 *
 * Key point: iOS `.ultraThinMaterial` heavily *blurs and desaturates* the
 * Aurora wash behind it, so the card reads as a clean neutral frosted surface –
 * you do not see sharp colour through it. Android has no cheap backdrop blur,
 * so a low-alpha fill over the *sharp* wash just lets the colour bleed through
 * and the card turns muddy. To match the iOS visual *result* we use a
 * near-opaque neutral fill + a subtle hairline border, which is closer to the
 * frosted material than a literal see-through surface would be.
 */
@Composable
fun WidgetCard(
    modifier: Modifier = Modifier,
    // 14 dp for home widgets; list rows pass Radius.listRow (12 dp) to match the
    // iOS list-card recipe, which is deliberately 2 pt tighter than WidgetCard.
    cornerRadius: Dp = Radius.card,
    // 16 dp horizontal / 12 dp vertical, matching the iOS WidgetCard insets.
    contentPadding: PaddingValues =
        PaddingValues(horizontal = Spacing.l, vertical = Spacing.m),
    // List rows carry a soft drop (iOS uses black@4 % r6 y2) so the stack reads
    // layered; home widgets stay flat and rely on the hairline alone.
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val colors = studAppColors()
    // Near-opaque so the card reads as a clean neutral surface instead of
    // letting the sharp Aurora wash bleed through (no backdrop blur on Android
    // to soften it). Fully opaque under high-contrast.
    val fillAlpha = when {
        rememberHighContrast() -> 1f
        colors.isDark -> 0.92f
        else -> 0.96f
    }

    val shape = RoundedCornerShape(cornerRadius)
    Card(
        modifier = if (shadowElevation > 0.dp) {
            modifier.shadow(
                elevation = shadowElevation,
                shape = shape,
                clip = false,
                // Low-alpha black on both channels approximates the iOS soft
                // drop instead of Material's heavier umbra/penumbra.
                ambientColor = Color.Black.copy(alpha = 0.04f),
                spotColor = Color.Black.copy(alpha = 0.04f),
            )
        } else {
            modifier
        },
        shape = shape,
        colors = CardDefaults.cardColors(
            // Tint the SECONDARY surface (neutral grey #F2F2F7 / #1B2129), not the
            // page background – matches the neutral tone of iOS .ultraThinMaterial
            // rather than a white-over-aurora wash.
            containerColor = colors.backgroundSecondary.copy(alpha = fillAlpha),
            contentColor = colors.onBackground,
        ),
        border = BorderStroke(0.5.dp, colors.cardHairline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(contentPadding)) {
            content()
        }
    }
}
