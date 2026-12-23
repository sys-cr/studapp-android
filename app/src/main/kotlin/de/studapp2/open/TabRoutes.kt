// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.feature.announcements.AnnouncementDetailScreen
import de.studapp2.open.feature.announcements.AnnouncementsScreen
import de.studapp2.open.feature.announcements.AnnouncementsViewModel
import de.studapp2.open.feature.courses.AnnouncementEditor
import de.studapp2.open.feature.courses.AnnouncementLecturerMenu
import de.studapp2.open.feature.courses.CoursesViewModel
import de.studapp2.open.feature.events.CalendarSubscribeViewModel
import de.studapp2.open.feature.events.EventsScreen
import de.studapp2.open.feature.events.EventsViewModel
import de.studapp2.open.feature.messages.ComposeMessageScreen
import de.studapp2.open.feature.messages.MessageDetailScreen
import de.studapp2.open.feature.messages.MessagesScreen
import de.studapp2.open.feature.messages.MessagesViewModel
import kotlinx.coroutines.flow.flowOf
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

// ── Tab routes – wire ViewModels with session parameters via Koin ────────────

@Composable
internal fun AnnouncementsRoute(
    session: SessionState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: AnnouncementsViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    // Lecturer edit and delete live with the course composer; the feed reuses them.
    val coursesVm: CoursesViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val detailId = selectedId
    val editing = rememberEditedAnnouncement(vm, editingId)
    if (editing != null) {
        BackHandler { editingId = null }
        AnnouncementEditor(
            viewModel = coursesVm,
            announcement = editing,
            onClose = { editingId = null },
            modifier = modifier,
        )
    } else if (detailId != null) {
        BackHandler { selectedId = null }
        AnnouncementDetailScreen(
            announcementId = detailId,
            viewModel = vm,
            onBack = { selectedId = null },
            modifier = modifier,
            actions = { announcement ->
                AnnouncementLecturerMenu(
                    viewModel = coursesVm,
                    announcement = announcement,
                    onEdit = { editingId = announcement.id },
                    onDeleted = { selectedId = null },
                )
            },
        )
    } else {
        BackHandler(onBack = onBack)
        AnnouncementsScreen(
            viewModel = vm,
            onItemClick = { selectedId = it.id },
            modifier = modifier,
        )
    }
}

/**
 * The announcement being edited, kept after its row disappears: a save that
 * finds it removed must leave the lecturer's text on screen, not close it.
 */
@Composable
private fun rememberEditedAnnouncement(vm: AnnouncementsViewModel, id: String?): Announcement? {
    val flow = remember(vm, id) { id?.let(vm::announcement) ?: flowOf(null) }
    val current by flow.collectAsStateWithLifecycle(initialValue = null)
    val last = remember(id) { arrayOfNulls<Announcement>(1) }
    current?.let { last[0] = it }
    return last[0].takeIf { id != null }
}

@Composable
internal fun MessagesRoute(
    session: SessionState,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
    composeRecipientId: String? = null,
    composeRecipientName: String? = null,
    onComposeConsumed: () -> Unit = {},
    openMessageId: String? = null,
    onMessageConsumed: () -> Unit = {},
) {
    val vm: MessagesViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    var selectedMessageId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCompose by rememberSaveable { mutableStateOf(false) }
    // Forward: prefilled subject/body carried into the composer (no recipient yet).
    var forwardSubject by rememberSaveable { mutableStateOf<String?>(null) }
    var forwardBody by rememberSaveable { mutableStateOf<String?>(null) }
    // A cross-tab "contact lecturer" request opens the composer pre-filled.
    LaunchedEffect(composeRecipientId) {
        if (composeRecipientId != null) showCompose = true
    }
    // A tap on a Home "Recent messages" row pushes that message's detail directly.
    LaunchedEffect(openMessageId) {
        if (openMessageId != null) {
            selectedMessageId = openMessageId
            onMessageConsumed()
        }
    }
    val detailId = selectedMessageId
    if (showCompose) {
        BackHandler {
            showCompose = false
            onComposeConsumed()
        }
        ComposeMessageScreen(
            viewModel = vm,
            onBack = {
                showCompose = false
                forwardSubject = null
                forwardBody = null
                onComposeConsumed()
            },
            initialRecipientId = composeRecipientId,
            initialRecipientName = composeRecipientName,
            initialSubject = forwardSubject,
            initialBody = forwardBody,
            modifier = modifier,
        )
    } else if (detailId != null) {
        BackHandler { selectedMessageId = null }
        MessageDetailScreen(
            messageId = detailId,
            viewModel = vm,
            onBack = { selectedMessageId = null },
            onForward = { subj, body ->
                forwardSubject = subj
                forwardBody = body
                selectedMessageId = null
                showCompose = true
            },
            modifier = modifier,
        )
    } else {
        MessagesScreen(
            viewModel = vm,
            onMessageClick = { selectedMessageId = it.id },
            onOpenSettings = onOpenSettings,
            onCompose = { showCompose = true },
            modifier = modifier,
        )
    }
}

@Composable
internal fun EventsRoute(
    session: SessionState,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
    onOpenCourse: ((String) -> Unit)? = null,
    openEventId: String? = null,
    onEventConsumed: () -> Unit = {},
) {
    val vm: EventsViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    // Owns the calendar key: where the site hands it out, the subscribe sheet
    // is one action instead of a trip through the browser.
    val subscribeVm: CalendarSubscribeViewModel = koinViewModel {
        org.koin.core.parameter.parametersOf(session.orgId, session.jsonApiBaseUrl)
    }
    EventsScreen(
        viewModel = vm,
        modifier = modifier,
        onOpenSettings = onOpenSettings,
        onOpenCourse = onOpenCourse,
        orgId = session.orgId,
        jsonApiBaseUrl = session.jsonApiBaseUrl,
        appPreferences = koinInject(),
        subscribeViewModel = subscribeVm,
        openEventId = openEventId,
        onEventConsumed = onEventConsumed,
    )
}
