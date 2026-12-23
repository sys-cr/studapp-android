// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.Lecturer
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRelativeTimestamp
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** A page reached from the course: back button, optional actions, scrolling content. */
@Composable
internal fun CoursePage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.s, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudAppBackButton(
                    title = title,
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
                    .padding(horizontal = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                content()
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}

/** The course description on its own page. */
@Composable
internal fun CourseDescriptionScreen(
    title: String,
    description: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    CoursePage(title = stringResource(R.string.course_description), onBack = onBack, modifier = modifier) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
        )
        Text(description, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
    }
}

/** Lecturers and tutors; a tap on a person writes them a message. */
@Composable
internal fun CourseLecturersScreen(
    lecturers: List<Lecturer>,
    onContactLecturer: ((Lecturer) -> Unit)?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CoursePage(title = stringResource(R.string.course_lecturers), onBack = onBack, modifier = modifier) {
        StudAppRimSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Spacing.l)) { CourseLecturersList(lecturers, onContactLecturer) }
        }
    }
}

/** The course's announcements, newest first; lecturers can write one from here. */
@Composable
internal fun CourseAnnouncementsScreen(
    announcements: List<Announcement>,
    onOpen: (Announcement) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onWrite: (() -> Unit)? = null,
) {
    val colors = studAppColors()
    CoursePage(
        title = stringResource(R.string.course_announcements),
        onBack = onBack,
        modifier = modifier,
    ) {
        // As on iOS the lecturer's way to write sits above the list.
        if (onWrite != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = HitTarget.minimum)
                    .clickable(role = Role.Button, onClick = onWrite),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Outlined.EditNote,
                    contentDescription = null,
                    tint = colors.accentOnSoft,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(Spacing.s))
                Text(
                    stringResource(R.string.course_create_announcement),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentOnSoft,
                )
            }
        }
        StudAppRimSurface(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Spacing.l)) {
                if (announcements.isEmpty()) {
                    Text(
                        stringResource(R.string.course_no_announcements),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
                val openLabel = stringResource(UiR.string.ui_a11y_open_announcement)
                announcements.forEachIndexed { index, announcement ->
                    if (index > 0) HorizontalDivider(Modifier.padding(vertical = Spacing.s))
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(onClickLabel = openLabel, role = Role.Button) { onOpen(announcement) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                announcement.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onBackground,
                            )
                            StudAppRelativeTimestamp(
                                epochSeconds = announcement.mkdate,
                                modifier = Modifier.padding(top = Spacing.xxs),
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
