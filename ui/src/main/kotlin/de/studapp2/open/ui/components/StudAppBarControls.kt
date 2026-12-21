// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** Visual height of the picker pill; the hit target is enlarged independently. */
private val PILL_HEIGHT = 32.dp

/** Value-label + down-chevron disclosure button – mirrors SwiftUI `StudAppPickerButton`. */
@Composable
fun StudAppPickerButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    // The clickable box carries the platform minimum touch target, so screen
    // readers and the accessibility checks see 48 dp; the pill drawn inside
    // stays visually compact and grows with the font scale.
    Box(
        modifier = modifier
            .heightIn(min = HitTarget.minimum)
            .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = PILL_HEIGHT)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.backgroundSecondary)
                .border(0.5.dp, colors.separator, RoundedCornerShape(8.dp))
                .padding(horizontal = Spacing.s + 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
            Spacer(Modifier.size(4.dp))
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Label flanked by prev/next chevrons – mirrors SwiftUI `StudAppStepperButton`. */
@Composable
fun StudAppStepperButton(
    label: String,
    backwardContentDescription: String,
    forwardContentDescription: String,
    onBackward: () -> Unit,
    onForward: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    Row(
        modifier = modifier.heightIn(min = HitTarget.minimum),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBackward,
            modifier = Modifier.size(HitTarget.minimum).clearAndSetSemantics {
                contentDescription = backwardContentDescription
                role = Role.Button
            },
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconButton(
            onClick = onForward,
            modifier = Modifier.size(HitTarget.minimum).clearAndSetSemantics {
                contentDescription = forwardContentDescription
                role = Role.Button
            },
        ) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
