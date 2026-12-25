// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.StudIpBody
import de.studapp2.open.ui.R
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.StudAppColors
import de.studapp2.open.ui.theme.studAppColors

/**
 * Announcement detail, the twin of the iOS `AnnouncementDetailView`: a header
 * with the back button, the title "Ankündigung" and the lecturer's [actions];
 * below it the hero card (dot, relative time, topic, date), the body card and,
 * when the announcement ends, the visibility card. Shared by the announcement
 * feed and a course's announcements, as on iOS. [announcement] null draws the
 * header alone.
 */
@Composable
fun StudAppAnnouncementDetail(
    announcement: Announcement?,
    backTitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            StudAppMainNavBar(
                title = stringResource(R.string.ui_announcement_title),
                titleWeight = FontWeight.Normal,
                leading = {
                    StudAppBackButton(
                        title = backTitle,
                        contentDescription = stringResource(R.string.ui_announcement_back),
                        onClick = onBack,
                    )
                },
                trailing = { if (announcement != null) actions() },
            )
            if (announcement == null) return@Column
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.l)
                    .padding(top = Spacing.l, bottom = Spacing.l + bottomBarInset()),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                HeroCard(title = announcement.title, published = announcement.mkdate)
                BodyCard(content = announcement.content)
                announcement.expire?.takeIf { it > 0 }?.let { ExpiryCard(expire = it) }
            }
        }
    }
}

/** Detail-card corner radius, one step up from the 12 dp list rows (iOS: 16 pt). */
private val DetailCardRadius = 16.dp

/** Card chrome of hero and body: near-opaque neutral fill, hairline, soft shadow (see WidgetCard). */
private fun Modifier.detailCardSurface(colors: StudAppColors): Modifier = this
    .shadow(
        elevation = 10.dp,
        shape = RoundedCornerShape(DetailCardRadius),
        ambientColor = Color.Black.copy(alpha = 0.05f),
        spotColor = Color.Black.copy(alpha = 0.05f),
    )
    .clip(RoundedCornerShape(DetailCardRadius))
    .background(colors.backgroundSecondary.copy(alpha = if (colors.isDark) 0.92f else 0.96f))
    .border(BorderStroke(0.5.dp, colors.cardHairline), RoundedCornerShape(DetailCardRadius))
    .padding(Spacing.l)

/** Brand dot and relative time, the topic as a 22 sp heading, then the long date. */
@Composable
private fun HeroCard(title: String, published: Long) {
    val colors = studAppColors()
    val date = rememberDateFormat(LocalizedDateFormat.Style.LONG_DATE).formatEpochSeconds(published)
    Column(
        Modifier.fillMaxWidth().detailCardSurface(colors),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(colors.accent))
            StudAppRelativeTimestamp(epochSeconds = published)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.onBackground,
            maxLines = HERO_TITLE_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = date,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}

private const val HERO_TITLE_LINES = 4

/**
 * The body as rich text, 17 sp like the iOS HTML view. No merged label on
 * the card: TalkBack must still reach each link in the text.
 */
@Composable
private fun BodyCard(content: String) {
    val colors = studAppColors()
    Column(Modifier.fillMaxWidth().detailCardSurface(colors)) {
        StudAppRichText(
            html = StudIpBody.toHtml(content.trim()),
            style = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
            linkColor = colors.accentOnSoft,
        )
    }
}

/** iOS system orange, the tint of a still visible announcement. */
private val OrangeLight = Color(0xFFFF9500)
private val OrangeDark = Color(0xFFFF9F0A)

/**
 * A second on the last day an announcement ending at [expire] is shown: Stud.IP
 * stores the midnight after that day.
 */
internal fun lastVisibleSecond(expire: Long): Long = expire - 1

/**
 * Until when the announcement is shown: orange with a clock while it is
 * visible, the warning colour with an exclamation mark once it has ended.
 * Status by icon and text as well, never by colour alone.
 */
@Composable
private fun ExpiryCard(expire: Long) {
    val colors = studAppColors()
    val expired = expire * MILLIS_PER_SECOND < LocalNowMillis.current()
    val tint = when {
        expired -> colors.warning
        colors.isDark -> OrangeDark
        else -> OrangeLight
    }
    val date = rememberDateFormat(LocalizedDateFormat.Style.ABBREVIATED_DATE)
        .formatEpochSeconds(lastVisibleSecond(expire))
    val headline = if (expired) {
        stringResource(R.string.ui_announcement_expired)
    } else {
        stringResource(R.string.ui_announcement_visible_until, date)
    }
    val hint = stringResource(R.string.ui_announcement_visible_until_hint)
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tint.copy(alpha = 0.10f))
            .border(BorderStroke(0.5.dp, tint.copy(alpha = 0.30f)), shape)
            .padding(horizontal = Spacing.m, vertical = Spacing.m)
            .clearAndSetSemantics { contentDescription = "$headline. $hint" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Icon(
            if (expired) Icons.Filled.Error else Icons.Outlined.Schedule,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = headline,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

private const val MILLIS_PER_SECOND = 1_000L
