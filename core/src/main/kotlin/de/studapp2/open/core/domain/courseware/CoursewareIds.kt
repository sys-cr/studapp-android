// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

/**
 * Checks every id that comes out of a Courseware answer before it can become
 * part of a request path or a web link.
 *
 * Payloads are written by whoever edits the page, so an id there is input,
 * not a reference: `"file_id": "../users/me"` must never turn into a request.
 * Pages, sections, blocks and units carry database integers, files a 32-digit
 * lower-case hex id. Anything else makes the block a fallback row and sends
 * nothing. The whole value has to match – a trailing line break, a slash, an
 * encoded `%2F` or a non-ASCII digit fails.
 */
object CoursewareIds {
    private val NUMERIC = Regex("[0-9]{1,18}")
    private val FILE = Regex("[0-9a-f]{32}")
    private val COURSE = Regex("[0-9A-Za-z]{1,64}")

    /** A page, section, block or unit id. */
    fun isElementId(value: String?): Boolean = value != null && NUMERIC.matches(value)

    /** A file-ref id. */
    fun isFileId(value: String?): Boolean = value != null && FILE.matches(value)

    /** A course id as it goes into the `cid` of a web link. */
    fun isCourseId(value: String?): Boolean = value != null && COURSE.matches(value)

    /** [value] when it is an element id, else null. */
    fun elementIdOrNull(value: String?): String? = value?.takeIf(::isElementId)

    /** [value] when it is a file id, else null. */
    fun fileIdOrNull(value: String?): String? = value?.takeIf(::isFileId)
}
