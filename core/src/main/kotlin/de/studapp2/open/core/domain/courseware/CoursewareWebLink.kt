// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import java.net.URI

/**
 * The address of a Courseware page in the Stud.IP web, built from the site's
 * own web address and validated ids – never from a URL in a payload.
 *
 * `dispatch.php/course/courseware/courseware/{unitId}?cid={courseId}#/structural_element/{elementId}`
 */
object CoursewareWebLink {

    /** The page's path relative to the web root (no leading slash), or null for an unusable id. */
    fun pagePath(unitId: String, courseId: String, elementId: String?): String? {
        if (!CoursewareIds.isElementId(unitId) || !CoursewareIds.isCourseId(courseId)) return null
        val base = "dispatch.php/course/courseware/courseware/$unitId?cid=$courseId"
        return when {
            elementId == null -> base
            CoursewareIds.isElementId(elementId) -> "$base#/structural_element/$elementId"
            else -> null
        }
    }

    /**
     * The full address below [webBaseUrl] (the site's web start page), or
     * null when the base is not an absolute http(s) address.
     */
    fun pageUrl(webBaseUrl: String?, path: String): String? {
        val base = webRoot(webBaseUrl) ?: return null
        return base + path
    }

    /**
     * The path the web-login ticket returns to: [path] itself, since the
     * plugin resolves `return_to` against the Stud.IP base URL already – no
     * leading slash, no host prefix (the plugin refuses both). `null` when
     * the site has no usable web address to begin with.
     */
    fun returnTo(webBaseUrl: String?, path: String): String? {
        webRoot(webBaseUrl) ?: return null
        return path
    }

    private fun webRoot(webBaseUrl: String?): String? {
        val raw = webBaseUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") return null
        if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return null
        if (uri.rawQuery != null || uri.rawFragment != null) return null
        return if (raw.endsWith("/")) raw else "$raw/"
    }
}
