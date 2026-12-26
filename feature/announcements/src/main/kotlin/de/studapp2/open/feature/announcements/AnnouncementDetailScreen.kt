// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.ui.components.StudAppAnnouncementDetail

/**
 * One announcement of the feed, the twin of the iOS `AnnouncementDetailView`.
 * Opening it marks it read; [actions] carries the lecturer's edit and delete.
 */
@Composable
fun AnnouncementDetailScreen(
    announcementId: String,
    viewModel: AnnouncementsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable (Announcement) -> Unit = {},
) {
    val current by remember(viewModel, announcementId) { viewModel.announcement(announcementId) }
        .collectAsStateWithLifecycle(initialValue = null)
    // The last record seen stays on screen when the row disappears (deleted
    // here or by a sync), so a confirmation can still be shown over it.
    val last = remember(announcementId) { arrayOfNulls<Announcement>(1) }
    current?.let { last[0] = it }
    val item = last[0]

    LaunchedEffect(announcementId) { viewModel.markRead(announcementId) }

    StudAppAnnouncementDetail(
        announcement = item,
        backTitle = stringResource(R.string.announcements_title),
        onBack = onBack,
        modifier = modifier,
        actions = { item?.let { actions(it) } },
    )
}
