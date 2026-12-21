// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import java.io.InputStream

/**
 * A document picked for upload, independent of where it comes from.
 *
 * The repository calls both members off the main thread; implementations may
 * block. [open] is called once per attempt, so a retry gets a fresh stream.
 */
interface UploadDocument {
    /** Display name, MIME type and byte count (if known). */
    fun describe(): Description

    /** Opens the content. The caller closes the stream. */
    fun open(): InputStream

    /**
     * Metadata of the picked document.
     *
     * @property name Display file name.
     * @property mimeType MIME type of the content.
     * @property size Content length in bytes, or null when unknown.
     */
    data class Description(val name: String, val mimeType: String, val size: Long?)
}
