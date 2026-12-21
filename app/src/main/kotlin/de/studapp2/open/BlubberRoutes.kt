// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.feature.blubber.BlubberChannelViewModel
import de.studapp2.open.feature.blubber.BlubberListViewModel
import de.studapp2.open.feature.blubber.BlubberNewChatViewModel
import de.studapp2.open.feature.blubber.BlubberParticipantsViewModel
import de.studapp2.open.feature.blubber.BlubberRoot
import de.studapp2.open.feature.blubber.BlubberViewModels
import org.koin.androidx.compose.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The chat surface as a full-screen overlay over the tabs, the way the widget
 * tile and the course card open it.
 *
 * @param session The signed-in institution.
 * @param onClose Returns to whatever was underneath.
 * @param modifier Layout modifier.
 * @param initialThreadId Opens straight into this channel, e.g. from a course.
 */
@Composable
internal fun BlubberRoute(
    session: SessionState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialThreadId: String? = null,
) {
    BlubberRoot(
        viewModels = rememberBlubberViewModels(session),
        onClose = onClose,
        modifier = modifier,
        initialThreadId = initialThreadId,
    )
}

/** Builds the chat's screen models from the app's own dependency graph. */
@Composable
private fun rememberBlubberViewModels(session: SessionState): BlubberViewModels = object : BlubberViewModels {
    @Composable
    override fun list(): BlubberListViewModel = koinViewModel {
        parametersOf(session.orgId, session.jsonApiBaseUrl)
    }

    @Composable
    override fun channel(threadId: String): BlubberChannelViewModel = koinViewModel(
        key = "blubber-channel-$threadId",
    ) {
        parametersOf(session.orgId, session.jsonApiBaseUrl, threadId)
    }

    @Composable
    override fun newChat(): BlubberNewChatViewModel = koinViewModel {
        parametersOf(session.orgId, session.jsonApiBaseUrl)
    }

    @Composable
    override fun participants(threadId: String): BlubberParticipantsViewModel = koinViewModel(
        key = "blubber-participants-$threadId",
    ) {
        parametersOf(session.orgId, session.jsonApiBaseUrl, threadId)
    }
}
