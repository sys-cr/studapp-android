// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Brand primary button – Campus Indigo fill, Lato bold label. Mirrors the iOS
 * StudAppPrimaryButton: three sizes, an optional leading icon, and a loading
 * spinner that disables the button while a long action runs.
 */
@Composable
fun StudAppPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: ButtonSize = ButtonSize.Regular,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    isLoading: Boolean = false,
) {
    val colors = studAppColors()
    val fullWidth = size != ButtonSize.Compact
    Button(
        onClick = onClick,
        modifier = modifier
            .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = HitTarget.minimum),
        enabled = enabled && !isLoading,
        shape = RoundedCornerShape(Radius.button),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = Color.White,
            // A button at work is not a button out of use: it keeps its colours.
            disabledContainerColor = if (isLoading) colors.accent else Color.Unspecified,
            disabledContentColor = if (isLoading) Color.White else Color.Unspecified,
        ),
    ) {
        if (isLoading) {
            StudAppSpinner(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(Spacing.s))
        } else if (leadingIcon != null) {
            Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Spacing.s))
        }
        Text(
            text = text,
            style = labelStyleForSize(size),
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun labelStyleForSize(size: ButtonSize) = when (size) {
    ButtonSize.Large -> MaterialTheme.typography.titleMedium
    ButtonSize.Regular -> MaterialTheme.typography.labelLarge
    ButtonSize.Compact -> MaterialTheme.typography.labelMedium
}

/**
 * The endless progress ring, as a still frame in previews and snapshots: the
 * endless spin never settles there, so a capture would wait for it forever.
 */
@Composable
fun StudAppSpinner(
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = ProgressIndicatorDefaults.CircularStrokeWidth,
) {
    if (LocalInspectionMode.current) {
        CircularProgressIndicator(
            progress = { STILL_PROGRESS },
            color = color,
            strokeWidth = strokeWidth,
            modifier = modifier,
        )
    } else {
        CircularProgressIndicator(color = color, strokeWidth = strokeWidth, modifier = modifier)
    }
}

private const val STILL_PROGRESS = 0.3f

/** Size presets for [StudAppPrimaryButton]. */
enum class ButtonSize { Large, Regular, Compact }
