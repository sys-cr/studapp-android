// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
/**
 * The chat surface: the conversation list, with a channel on top of it.
 *
 * While a channel is open the list stops polling. It is behind the channel,
 * so it would be asking the server for something nobody can see – and the
 * channel is already polling for itself. On the way back the list re-reads
 * the local store, so the unread counts are right the moment it reappears.
 *
 * @param viewModels Builds the screen models; supplied where the app's dependencies live.
 * @param onClose Leaves the chat surface.
 * @param modifier Layout modifier.
 * @param initialThreadId Opens straight into this channel instead of the list.
 */
@Composable
fun BlubberRoot(
    viewModels: BlubberViewModels,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialThreadId: String? = null,
) {
    val listViewModel = viewModels.list()
    var openThreadId by rememberSaveable { mutableStateOf(initialThreadId) }
    var showsNewChat by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(listViewModel) {
        listViewModel.start()
        onDispose { listViewModel.stop() }
    }
    DisposableEffect(openThreadId) {
        if (openThreadId != null) listViewModel.stop() else listViewModel.resume()
        onDispose { }
    }
    BackHandler(enabled = openThreadId == null, onBack = onClose)

    CompositionLocalProvider(LocalBlubberViewModels provides viewModels) {
        val threadId = openThreadId
        if (threadId == null) {
            BlubberListScreen(
                viewModel = listViewModel,
                onChannelClick = { openThreadId = it.id },
                onNewChat = { showsNewChat = true },
                onClose = onClose,
                modifier = modifier,
            )
        } else {
            BlubberChannelScreen(
                viewModel = viewModels.channel(threadId),
                // A channel opened straight from a course has no list behind
                // it; leaving it leaves the chats rather than showing one.
                onBack = if (threadId == initialThreadId) {
                    onClose
                } else {
                    { openThreadId = null }
                },
                modifier = modifier,
            )
        }
        if (showsNewChat) {
            BlubberNewChatSheet(
                onCreated = { thread ->
                    showsNewChat = false
                    listViewModel.refresh()
                    openThreadId = thread.id
                },
                onDismiss = { showsNewChat = false },
            )
        }
    }
}
