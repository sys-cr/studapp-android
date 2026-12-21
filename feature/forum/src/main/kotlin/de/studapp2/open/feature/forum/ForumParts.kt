// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.components.LocalNowMillis
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** Back button with a title, as on the other pages of a course. */
@Composable
internal fun ForumTopBar(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.s, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudAppBackButton(
            title = title,
            contentDescription = stringResource(R.string.forum_back),
            onClick = onBack,
        )
    }
}

/** The API does not serve this forum: say so and offer the website. */
@Composable
internal fun ForumWebFallback(onOpenWeb: (() -> Unit)?) {
    StudAppEmptyState(
        icon = Icons.Outlined.Language,
        title = stringResource(R.string.forum_fallback_title),
        description = stringResource(R.string.forum_fallback_desc),
        actionLabel = stringResource(R.string.forum_open_web),
        onAction = onOpenWeb,
        modifier = Modifier.testTag("forum.fallback"),
    )
}

/** Nothing loaded and nothing stored: try again, or go to the website. */
@Composable
internal fun ForumError(onRetry: () -> Unit, onOpenWeb: (() -> Unit)?) {
    StudAppErrorState(
        title = stringResource(R.string.forum_error_title),
        message = stringResource(R.string.forum_error_message),
        retryLabel = stringResource(R.string.forum_retry),
        onRetry = onRetry,
        secondaryLabel = stringResource(R.string.forum_open_web),
        onSecondary = onOpenWeb,
        modifier = Modifier.testTag("forum.error"),
    )
}

/** Marks a view that shows what was stored because the server did not answer. */
@Composable
internal fun ForumStaleBanner() {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.backgroundSecondary, RoundedCornerShape(Radius.card))
            .padding(Spacing.m)
            .testTag("forum.stale"),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Text(
            stringResource(R.string.forum_stale),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

/** How long ago something happened, in the wording of the chat. */
@Composable
internal fun forumTimeText(epochSeconds: Long): String {
    // Reading the configuration re-renders the text after a language change.
    LocalConfiguration.current
    return DateUtils.getRelativeTimeSpanString(
        epochSeconds * MILLIS_PER_SECOND,
        LocalNowMillis.current(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

private const val MILLIS_PER_SECOND = 1_000L
