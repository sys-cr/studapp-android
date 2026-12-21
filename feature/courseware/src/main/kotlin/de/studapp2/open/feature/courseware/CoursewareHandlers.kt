// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import de.studapp2.open.core.domain.courseware.CoursewareFileKind
import de.studapp2.open.core.domain.courseware.CoursewareTree

/**
 * What Courseware hands to the app.
 *
 * @property openWeb Opens a path below the site's web root in the browser
 *   (with a web-login ticket where the instance offers one).
 * @property openExternal Opens an https address the person chose in the browser.
 * @property openBlubber Opens a chat thread; null when the site has no chat.
 * @property instanceHosts Host names of the instance, for recognising its pictures.
 */
data class CoursewareActions(
    val openWeb: (path: String) -> Unit,
    val openExternal: (url: String) -> Unit,
    val openBlubber: ((threadId: String) -> Unit)? = null,
    val instanceHosts: Set<String> = emptySet(),
)

/** What the page can do. */
data class PageHandlers(
    val onBack: () -> Unit,
    val onGoTo: (elementId: String) -> Unit,
    val onOpenPage: (elementId: String) -> Unit,
    val onRetry: () -> Unit,
    val onOpenWeb: (elementId: String?) -> Unit,
    val onOpenUnitInWeb: () -> Unit,
    val blocks: BlockHandlers,
)

/**
 * What the blocks of a page can do.
 *
 * @property openFile Opens a Stud.IP file: its id, its kind (null for a folder entry).
 */
data class BlockHandlers(
    val instanceHosts: Set<String>,
    val images: CoursewareImageLoader?,
    val openExternal: (String) -> Unit,
    val openBlubber: ((String) -> Unit)?,
    val openWeb: () -> Unit,
    val openPage: (String) -> Unit,
    val openFile: (fileId: String, kind: CoursewareFileKind?) -> Unit,
    val tree: CoursewareTree? = null,
    val currentElementId: String? = null,
)
