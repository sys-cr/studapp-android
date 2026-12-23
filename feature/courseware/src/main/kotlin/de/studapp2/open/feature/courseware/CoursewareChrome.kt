// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** The system blue iOS gives buttons and links that set no colour of their own. */
@Composable
internal fun systemBlue(): Color = if (studAppColors().isDark) SYSTEM_BLUE_DARK else SYSTEM_BLUE_LIGHT

private val SYSTEM_BLUE_LIGHT = Color(0xFF007AFF)
private val SYSTEM_BLUE_DARK = Color(0xFF0A84FF)

/** A symbol size that grows with the text, as iOS symbols do (`relativeTo:`). */
@Composable
internal fun symbolSize(size: Dp): Dp = with(LocalDensity.current) { size.value.sp.toDp() }

/** From this font scale on, rows give the icon's room to the text, as iOS does at accessibility sizes. */
internal const val ACCESSIBILITY_FONT_SCALE = 1.5f

/** True at text sizes where iOS switches to its accessibility layout. */
@Composable
internal fun isAccessibilitySize(): Boolean = LocalDensity.current.fontScale >= ACCESSIBILITY_FONT_SCALE

/**
 * The bar of a Courseware screen: back with the title of where it leads,
 * then this screen's title, then the actions.
 */
@Composable
internal fun CoursewareTopBar(
    backTitle: String,
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = BAR_HEIGHT)
            .padding(horizontal = Spacing.s, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudAppBackButton(
            title = backTitle,
            contentDescription = stringResource(R.string.courseware_back),
            onClick = onBack,
        )
        // The title takes all room the back button and the actions leave.
        Box(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Normal,
                color = studAppColors().onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        actions()
    }
}

private val BAR_HEIGHT = 64.dp

/** "Not released yet" with a lock; the words carry the meaning, not the symbol. */
@Composable
internal fun LockedLine(modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(
            Icons.Filled.Lock,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(symbolSize(14.dp)),
        )
        Text(
            stringResource(R.string.courseware_locked),
            style = CoursewareType.footnote,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariant,
        )
    }
}

/** "Not up to date" over content from the session memory, in one line. */
@Composable
internal fun CoursewareStaleBanner() {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary, RoundedCornerShape(BUTTON_RADIUS))
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .semantics(mergeDescendants = true) {}
            .testTag("courseware.stale"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(
            Icons.Outlined.History,
            contentDescription = null,
            tint = colors.onBackground,
            modifier = Modifier.size(symbolSize(16.dp)),
        )
        Text(
            stringResource(R.string.courseware_stale),
            style = CoursewareType.footnote,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
        )
    }
}

/** The corner of buttons and small surfaces on iOS (`Radius.button`). */
internal val BUTTON_RADIUS = 10.dp

/** An error with retry; the text follows what went wrong. */
@Composable
internal fun CoursewareError(failure: CoursewareFailure, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val unavailable = failure.withdrawsAccess
    StudAppErrorState(
        title = stringResource(
            if (unavailable) R.string.courseware_unavailable_title else R.string.courseware_error_title,
        ),
        message = stringResource(errorMessage(failure)),
        retryLabel = stringResource(R.string.courseware_retry),
        onRetry = onRetry,
        modifier = modifier.testTag("courseware.error"),
    )
}

/** The message per failure class, as iOS words them. */
internal fun errorMessage(failure: CoursewareFailure): Int = when (failure) {
    CoursewareFailure.Offline, CoursewareFailure.Server -> R.string.courseware_error_message
    CoursewareFailure.Unauthorized -> R.string.courseware_error_signed_out
    CoursewareFailure.Forbidden, CoursewareFailure.NotFound -> R.string.courseware_gone
    CoursewareFailure.Rejected, CoursewareFailure.Other -> R.string.courseware_error_generic
}

/**
 * The wait for Courseware: a spinner in a soft disc with "Loading …" below,
 * announced as one element.
 */
@Composable
internal fun CoursewareLoadingIndicator(modifier: Modifier = Modifier) {
    val colors = studAppColors()
    val label = stringResource(R.string.courseware_loading_a11y)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xxl)
            .clearAndSetSemantics { contentDescription = label }
            .testTag("courseware.loading"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Box(Modifier.size(DISC).background(colors.accentSoft, CircleShape), contentAlignment = Alignment.Center) {
            // Previews and snapshots render a still frame; the endless spin never settles.
            if (LocalInspectionMode.current) {
                CircularProgressIndicator(progress = { STILL_PROGRESS }, color = colors.accent)
            } else {
                CircularProgressIndicator(color = colors.accent)
            }
        }
        Text(
            stringResource(R.string.courseware_loading),
            style = CoursewareType.subheadline,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private val DISC = 88.dp

private const val STILL_PROGRESS = 0.3f

/**
 * "Open in browser": the default browser, never a view in the app, signed in
 * by a one-time ticket where the site offers one.
 */
@Composable
internal fun CoursewareWebButton(title: String, onClick: () -> Unit) {
    val colors = studAppColors()
    val hint = stringResource(R.string.courseware_opens_browser)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HitTarget.minimum)
            .clickable(role = Role.Button, onClickLabel = hint, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            tint = colors.accentOnSoft,
            modifier = Modifier.size(symbolSize(16.dp)),
        )
        Text(title, style = CoursewareType.subheadline, fontWeight = FontWeight.SemiBold, color = colors.accentOnSoft)
    }
}

/** Text cut at its size limit: says so and leads to the whole page in the web. */
@Composable
internal fun TruncatedNote(onOpenWeb: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            stringResource(R.string.courseware_truncated),
            style = CoursewareType.footnote,
            fontWeight = FontWeight.SemiBold,
            color = studAppColors().onSurfaceVariant,
        )
        CoursewareWebButton(stringResource(R.string.courseware_open_in_browser), onOpenWeb)
    }
}
