// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * A folder in the Stud.IP file system.
 *
 * @property id Stud.IP folder id.
 * @property name Raw folder name.
 * @property description Optional description text.
 * @property folderId Id of the parent folder, or null for a root folder.
 * @property courseId Course the folder belongs to, if any.
 * @property mkdate Creation time in epoch seconds.
 * @property chdate Last change time in epoch seconds.
 * @property orgId Organization the folder was synced from.
 */
data class Folder(
    val id: String,
    val name: String,
    val description: String?,
    val folderId: String?,
    val courseId: String?,
    val mkdate: Long,
    val chdate: Long,
    val orgId: String,
    /** Server authority: false = locked, the folder must not be opened. */
    val isReadable: Boolean = true,
    /** Server authority: true = uploads are allowed into this folder. */
    val isWritable: Boolean = false,
) {
    /** Display name with the internal Stud.IP course code stripped (mirrors iOS). */
    val displayName: String get() = EventTitleCleaner.clean(name)
}
