// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** Multi-select indicator for list rows – mirrors SwiftUI `StudAppSelectionToggle`. */
@Composable
fun StudAppSelectionToggle(isSelected: Boolean, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Icon(
        imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
        contentDescription = null,
        tint = if (isSelected) colors.accent else colors.onSurfaceVariant,
        modifier = modifier.size(24.dp).clearAndSetSemantics {},
    )
}

/** Back-affordance for the nav bar – mirrors SwiftUI `StudAppBackButton`. */
@Composable
fun StudAppBackButton(
    title: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = HitTarget.minimum).clearAndSetSemantics {
            this.contentDescription = contentDescription
            role = Role.Button
            onClick {
                onClick()
                true
            }
        },
    ) {
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = null,
            tint = colors.onBackground,
            modifier = Modifier.size(22.dp),
        )
        Text(
            title,
            fontSize = 17.sp,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The real wall clock, the default of [LocalNowMillis]. */
val SystemNowMillis: () -> Long = { System.currentTimeMillis() }

/** Current wall-clock time in epoch millis; replaced in snapshot tests so relative times stay stable. */
val LocalNowMillis = staticCompositionLocalOf { SystemNowMillis }

/** Whether the clock is pinned (snapshot tests): time does not move, so nothing should animate. */
@Composable
fun isClockPinned(): Boolean = LocalNowMillis.current !== SystemNowMillis

/**
 * Relative timestamp, mirroring SwiftUI `StudAppRelativeTimestamp`. Uses Android's
 * localized [DateUtils.getRelativeTimeSpanString] – the idiomatic Android equivalent
 * of the iOS relative-time bucketization (system-localized, de + en for free).
 */
@Composable
fun StudAppRelativeTimestamp(
    epochSeconds: Long,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 13.sp,
) {
    val colors = studAppColors()
    Text(relativeTimeText(epochSeconds), modifier = modifier, fontSize = fontSize, color = colors.onSurfaceVariant)
}

/** How long ago [epochSeconds] was, in the words [StudAppRelativeTimestamp] shows. */
@Composable
fun relativeTimeText(epochSeconds: Long): String =
    DateUtils.getRelativeTimeSpanString(
        epochSeconds * 1000,
        LocalNowMillis.current(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()

/** Bottom action bar shown during multi-select edit mode – mirrors SwiftUI `StudAppEditModeBar`. */
@Composable
fun StudAppEditModeBar(
    leadingTitle: String,
    leadingEnabled: Boolean,
    onLeading: () -> Unit,
    primaryTitle: String,
    primaryEnabled: Boolean,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(colors.backgroundSecondary)
            .border(0.5.dp, colors.separator)
            .padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onLeading, enabled = leadingEnabled) {
            Text(leadingTitle, color = if (leadingEnabled) colors.accentOnSoft else colors.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        StudAppPrimaryButton(text = primaryTitle, onClick = onPrimary, enabled = primaryEnabled)
    }
}
