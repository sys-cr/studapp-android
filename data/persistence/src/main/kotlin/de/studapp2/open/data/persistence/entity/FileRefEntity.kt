// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.FileRef

@Entity(
    tableName = "file_refs",
    indices = [Index("orgId"), Index("folderId")],
)
data class FileRefEntity(
    @PrimaryKey val id: String,
    val orgId: String,
    val folderId: String,
    val courseId: String?,
    val name: String,
    val description: String?,
    val mimeType: String?,
    val size: Long,
    val isDownloadable: Boolean,
    val isReadable: Boolean = true,
    val downloadUrl: String?,
    val mkdate: Long,
    val chdate: Long,
    val ownerId: String? = null,
) {
    fun toDomain() = FileRef(
        id = id, name = name, description = description, mimeType = mimeType,
        size = size, mkdate = mkdate, chdate = chdate, folderId = folderId,
        courseId = courseId, downloadUrl = downloadUrl,
        isDownloadable = isDownloadable, isReadable = isReadable, orgId = orgId,
        ownerId = ownerId,
    )
}
