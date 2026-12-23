// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.FileRef

/** One block of the Files root: a course and its files, newest first. */
data class CourseFileGroup(val course: Course, val files: List<FileRef>)

/**
 * The course blocks of the Files root, as on iOS: only courses that have files,
 * each course's files newest first, and the block with the newest file on top.
 */
internal fun groupCourseFiles(courses: List<Pair<Course, List<FileRef>>>): List<CourseFileGroup> =
    courses
        .filter { (_, files) -> files.isNotEmpty() }
        .map { (course, files) -> CourseFileGroup(course, files.sortedByDescending { it.mkdate }) }
        .sortedByDescending { group -> group.files.first().mkdate }

/**
 * Narrows the blocks to [query], as on iOS: a block whose course title matches
 * keeps all its files; otherwise only the files whose name matches stay, and a
 * block without a match goes. A blank query changes nothing.
 */
internal fun filterCourseFiles(groups: List<CourseFileGroup>, query: String): List<CourseFileGroup> {
    val needle = query.trim()
    if (needle.isEmpty()) return groups
    return groups.mapNotNull { group ->
        if (group.course.displayTitle.contains(needle, ignoreCase = true)) {
            group
        } else {
            val matches = group.files.filter { it.name.contains(needle, ignoreCase = true) }
            if (matches.isEmpty()) null else group.copy(files = matches)
        }
    }
}
