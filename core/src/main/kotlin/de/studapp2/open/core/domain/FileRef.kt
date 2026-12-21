// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A file reference inside a Stud.IP folder.
 *
 * @property id Stud.IP file-ref id.
 * @property name File name including extension.
 * @property description Optional description text.
 * @property mimeType MIME type, if known.
 * @property size File size in bytes.
 * @property mkdate Creation time in epoch seconds.
 * @property chdate Last change time in epoch seconds.
 * @property folderId Id of the containing folder.
 * @property courseId Course the file belongs to, if any.
 * @property downloadUrl URL of the file content, if provided.
 * @property isDownloadable Whether the server allows downloading the file.
 * @property isReadable Whether the server allows reading the file.
 * @property orgId Organization the file was synced from.
 */
data class FileRef(
    val id: String,
    val name: String,
    val description: String?,
    val mimeType: String?,
    val size: Long,
    val mkdate: Long,
    val chdate: Long,
    val folderId: String,
    val courseId: String?,
    val downloadUrl: String?,
    val isDownloadable: Boolean = false,
    val isReadable: Boolean = true,
    val orgId: String,
    /** Id of the user who owns/uploaded the file (`relationships.owner`); drives
     *  the "uploaded by me" recent-files section. */
    val ownerId: String? = null,
)
