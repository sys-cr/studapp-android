// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.StudIpBody
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRichText
import de.studapp2.open.ui.components.WidgetCard
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.format.LocalizedDateFormat
import de.studapp2.open.ui.format.rememberDateFormat
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

@Composable
internal fun CourseAnnouncementDetail(
    announcement: Announcement,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    val colors = studAppColors()
    val dateFmt = rememberDateFormat(LocalizedDateFormat.Style.DATE)
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.s, end = Spacing.l, top = Spacing.xs, bottom = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudAppBackButton(
                    title = stringResource(R.string.course_announcements),
                    contentDescription = stringResource(R.string.course_back),
                    onClick = onBack,
                )
                Spacer(Modifier.weight(1f))
                actions()
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = bottomBarInset())
                    .padding(Spacing.l),
            ) {
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackground,
                )
                Text(
                    text = dateFmt.formatEpochSeconds(announcement.mkdate),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                WidgetCard(Modifier.fillMaxWidth().padding(top = Spacing.l)) {
                    // Parsed once per body; links stay tappable and readable by TalkBack.
                    StudAppRichText(
                        html = StudIpBody.toHtml(announcement.content.trim()),
                        style = MaterialTheme.typography.bodyMedium.copy(color = colors.onBackground),
                        linkColor = colors.accent,
                    )
                }
                announcement.expire?.takeIf { it > 0 }?.let { exp ->
                    val expired = exp < System.currentTimeMillis() / 1000
                    Text(
                        text = stringResource(
                            if (expired) {
                                R.string.course_announcement_expired
                            } else {
                                R.string.course_announcement_expires
                            },
                            dateFmt.formatEpochSeconds(exp),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (expired) colors.dangerOnSurface else colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.s),
                    )
                }
            }
        }
    }
}
