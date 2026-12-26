// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Modal-style linear-progress overlay for bulk actions that hit the network
 * (e.g. bulk mark-as-read patching a batch with a small concurrency limit).
 * A dimmed scrim covers the screen and swallows touches; a centered card shows
 * a determinate [progress] bar and a short [title]. The card is a live region
 * with a progress range, so screen-reader users hear the progress; the caller
 * takes the covered content out of their reach.
 *
 * Convention: show only for large batches (≥ 10 items) so a 3-tap edit doesn't
 * flash a modal. The visual twin of the iOS `StudAppBulkProgressOverlay`.
 */
@Composable
fun StudAppBulkProgressOverlay(
    title: String,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f))
            // Swallow taps so the list behind the modal can't be interacted with.
            .pointerInput(Unit) { detectTapGestures {} },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .shadow(12.dp, RoundedCornerShape(Radius.sheet))
                .clip(RoundedCornerShape(Radius.sheet))
                .background(colors.backgroundSecondary)
                .border(0.5.dp, colors.separator, RoundedCornerShape(Radius.sheet))
                .padding(Spacing.xl)
                .clearAndSetSemantics {
                    contentDescription = title
                    progressBarRangeInfo = ProgressBarRangeInfo(clamped, 0f..1f)
                    liveRegion = LiveRegionMode.Polite
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            LinearProgressIndicator(
                progress = { clamped },
                modifier = Modifier.width(240.dp),
                color = colors.accent,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
