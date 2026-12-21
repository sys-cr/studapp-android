// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.StudIpBody
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColors
import de.studapp2.open.ui.theme.studAppColors

@Composable
fun AnnouncementDetailScreen(
    announcementId: String,
    viewModel: AnnouncementsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable (Announcement) -> Unit = {},
) {
    val current by viewModel.announcement(announcementId).collectAsStateWithLifecycle(initialValue = null)
    // The last record seen stays on screen when the row disappears (deleted
    // here or by a sync), so a confirmation can still be shown over it.
    val last = remember(announcementId) { arrayOfNulls<Announcement>(1) }
    current?.let { last[0] = it }
    val item = last[0]

    LaunchedEffect(announcementId) { viewModel.markRead(announcementId) }

    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.s, end = Spacing.l, top = Spacing.xs, bottom = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudAppBackButton(
                    title = stringResource(R.string.announcements_title),
                    contentDescription = stringResource(R.string.announcements_back),
                    onClick = onBack,
                )
                Spacer(Modifier.weight(1f))
                item?.let { actions(it) }
            }
            val a = item ?: return@Column
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset())
                    .padding(Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                HeroCard(title = a.title, mkdate = a.mkdate)
                BodyCard(content = a.content)
                a.expire?.takeIf { it > 0 }?.let { exp -> ExpiryCard(expire = exp) }
            }
        }
    }
}

/** Detail-card corner radius (16dp), one step up from the 12dp list rows. */
private val DetailCardRadius = 16.dp

/** Shared hero/body card chrome: glass-tinted surface, hairline border, soft shadow. */
private fun Modifier.detailCardSurface(colors: StudAppColors): Modifier = this
    .shadow(
        elevation = 10.dp,
        shape = RoundedCornerShape(DetailCardRadius),
        ambientColor = Color.Black.copy(alpha = 0.05f),
        spotColor = Color.Black.copy(alpha = 0.05f),
    )
    .clip(RoundedCornerShape(DetailCardRadius))
    // Near-opaque neutral fill, matching WidgetCard – a low-alpha surface let
    // the sharp Aurora wash bleed through and read as a tinted inner panel.
    .background(colors.backgroundSecondary.copy(alpha = if (colors.isDark) 0.92f else 0.96f))
    .border(
        BorderStroke(0.5.dp, colors.cardHairline),
        RoundedCornerShape(DetailCardRadius),
    )
    .padding(Spacing.l)

/** Hero card: brand dot + relative timestamp, the topic title, and an absolute date. */
@Composable
private fun HeroCard(title: String, mkdate: Long) {
    val colors = studAppColors()
    val dateStr = rememberDateFormat(LocalizedDateFormat.Style.DATE).formatEpochSeconds(mkdate)
    Column(Modifier.fillMaxWidth().detailCardSurface(colors)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .padding(end = Spacing.xs)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
            StudAppRelativeTimestamp(epochSeconds = mkdate)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            modifier = Modifier.padding(top = Spacing.xs).semantics { heading() },
        )
        Text(
            dateStr,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xxs),
        )
    }
}

/** Body card: sanitized rich-text rendering of the (HTML-sourced) announcement body. */
@Composable
private fun BodyCard(content: String) {
    val colors = studAppColors()
    Column(Modifier.fillMaxWidth().detailCardSurface(colors)) {
        StudAppRichText(
            html = StudIpBody.toHtml(content),
            style = MaterialTheme.typography.bodyMedium.copy(color = colors.onBackground),
            linkColor = colors.accentOnSoft,
        )
    }
}

/**
 * Expiry card: warning-tinted surface with a status icon, a bold valid-until
 * (or expired) line, and a secondary hint. Status is carried by icon + text +
 * background, never colour alone.
 */
@Composable
private fun ExpiryCard(expire: Long) {
    val colors = studAppColors()
    val expired = expire < System.currentTimeMillis() / 1000
    val tint = colors.warning
    val dateStr = rememberDateFormat(LocalizedDateFormat.Style.DATE).formatEpochSeconds(expire)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.10f))
            .border(
                BorderStroke(0.5.dp, tint.copy(alpha = 0.30f)),
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = Spacing.m, vertical = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (expired) Icons.Default.Error else Icons.Default.EventBusy,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.padding(end = Spacing.m).size(20.dp),
        )
        Column {
            Text(
                text = stringResource(
                    if (expired) R.string.announcements_expired else R.string.announcements_expires,
                    dateStr,
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
            )
            Text(
                text = stringResource(R.string.announcements_expiry_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
