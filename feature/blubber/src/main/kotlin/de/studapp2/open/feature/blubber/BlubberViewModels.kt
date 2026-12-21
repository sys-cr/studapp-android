// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Builds the screen models the chat surface needs.
 *
 * The feature module does not know how the app assembles its dependencies, and
 * the sheets are opened deep inside the surface rather than by the caller, so
 * they ask for their model here instead of having one handed down through
 * every composable in between.
 */
interface BlubberViewModels {
    /** The conversation list. */
    @Composable
    fun list(): BlubberListViewModel

    /** One open channel. */
    @Composable
    fun channel(threadId: String): BlubberChannelViewModel

    /** A private chat being set up. */
    @Composable
    fun newChat(): BlubberNewChatViewModel

    /** The participants of a private chat. */
    @Composable
    fun participants(threadId: String): BlubberParticipantsViewModel
}

/** The screen models of the surrounding chat surface. */
val LocalBlubberViewModels = staticCompositionLocalOf<BlubberViewModels> {
    error("A chat screen was shown outside of BlubberRoot")
}
