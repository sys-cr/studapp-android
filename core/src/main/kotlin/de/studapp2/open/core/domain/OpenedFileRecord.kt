// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A file this device has opened, with the local stamp of when.
 *
 * The server carries no such signal: the trail is created by using the app and
 * is therefore personal behavioural data, which is why it belongs in the data
 * export even though the file itself is institutional course material.
 */
data class OpenedFileRecord(
    val fileId: String,
    val name: String,
    val mimeType: String?,
    val size: Long,
    /** Seconds since the epoch, local to this device. */
    val openedAt: Long,
)
