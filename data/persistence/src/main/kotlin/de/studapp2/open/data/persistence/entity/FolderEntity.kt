// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.studapp2.open.core.domain.Folder

@Entity(
    tableName = "folders",
    indices = [Index("orgId"), Index("parentFolderId"), Index("courseId")],
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val orgId: String,
    val parentFolderId: String?,
    val courseId: String?,
    val name: String,
    val description: String?,
    val mkdate: Long,
    val chdate: Long,
    val isReadable: Boolean = true,
    val isWritable: Boolean = false,
) {
    fun toDomain() = Folder(
        id = id, name = name, description = description, folderId = parentFolderId,
        courseId = courseId, mkdate = mkdate, chdate = chdate, orgId = orgId,
        isReadable = isReadable, isWritable = isWritable,
    )
}
