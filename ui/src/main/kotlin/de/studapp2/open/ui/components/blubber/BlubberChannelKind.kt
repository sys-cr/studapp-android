// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.School
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import de.studapp2.open.ui.theme.studAppColors

/** Kind of chat channel as the conversation list shows it. */
enum class BlubberChannelKind {
    /** A chat between people who chose each other. */
    PrivateChat,

    /** The channel of a course. */
    Course,

    /** The channel of an institute. */
    Institute,

    /** The institution-wide public stream. */
    Stream,
}

/** Icon of a channel kind; the kind is carried by icon, tint and wording alike. */
internal val BlubberChannelKind.icon: ImageVector
    get() = when (this) {
        BlubberChannelKind.PrivateChat -> Icons.Filled.People
        BlubberChannelKind.Course -> Icons.Filled.School
        BlubberChannelKind.Institute -> Icons.Filled.Business
        BlubberChannelKind.Stream -> Icons.Filled.Language
    }

/** Tint of a channel kind; never the only carrier of the meaning. */
@Composable
internal fun BlubberChannelKind.tint(): Color = with(studAppColors()) {
    when (this@tint) {
        BlubberChannelKind.PrivateChat -> accent
        BlubberChannelKind.Course -> info
        BlubberChannelKind.Institute -> warning
        BlubberChannelKind.Stream -> success
    }
}
