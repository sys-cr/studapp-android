// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.courseware.CoursewareFileInfo

/** The file as the shared download route takes it. */
internal fun CoursewareFileInfo.toFileRef(courseId: String?, orgId: String) = FileRef(
    id = id,
    name = name,
    description = null,
    mimeType = mimeType,
    size = size,
    mkdate = changedAt,
    chdate = changedAt,
    folderId = "",
    courseId = courseId,
    downloadUrl = null,
    isDownloadable = isDownloadable,
    orgId = orgId,
)
