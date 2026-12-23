// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.ui.components.StudAppAnnouncementDetail

/** A course announcement in the same detail the announcement feed shows, as on iOS. */
@Composable
internal fun CourseAnnouncementDetail(
    announcement: Announcement,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    StudAppAnnouncementDetail(
        announcement = announcement,
        backTitle = stringResource(R.string.course_announcements),
        onBack = onBack,
        modifier = modifier,
        actions = actions,
    )
}
