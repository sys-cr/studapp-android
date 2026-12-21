// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.Organization
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CoursewareIdsAndLinksTest {

    @ParameterizedTest
    @ValueSource(strings = ["", "..", "1/2", "1%2F2", "12\n", " 12", "-1", "1.5", "١٢", "1234567890123456789", "12a"])
    fun `element ids reject everything but plain digits`(id: String) {
        assertFalse(CoursewareIds.isElementId(id))
    }

    @Test
    fun `plain ids pass`() {
        assertTrue(CoursewareIds.isElementId("1"))
        assertTrue(CoursewareIds.isElementId("123456789012345678"))
        assertTrue(CoursewareIds.isFileId("c86a2f0fcf5e9418296413f3d37aa5e5"))
        assertFalse(CoursewareIds.isFileId("c86a2f0fcf5e9418296413f3d37aa5e5\n"))
        assertFalse(CoursewareIds.isElementId(null))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "http://example.org/unsicher", "javascript:alert(1)", "intent://x#Intent;end", "studapp://x",
            "https://user:pw@example.org/", "https:///nohost", "data:text/html,x",
        ],
    )
    fun `link schemes other than https are not opened`(url: String) {
        assertFalse(ExternalLinkSanitizer.isSafe(url))
    }

    @Test
    fun `web address of a page`() {
        val path = CoursewareWebLink.pagePath("1", "a07535cf2f8a72df33c12ddfa4b53dde", "4")

        assertEquals(
            "dispatch.php/course/courseware/courseware/1?cid=a07535cf2f8a72df33c12ddfa4b53dde#/structural_element/4",
            path,
        )
        val url = CoursewareWebLink.pageUrl("https://studip.example.org/", path!!)
        assertEquals("https://studip.example.org/$path", url)
        assertEquals("https://h.example/studip/$path", CoursewareWebLink.pageUrl("https://h.example/studip", path))
        // return_to is relative to the Stud.IP base already (the plugin resolves
        // it), so it is the path itself – no host, no leading slash.
        assertEquals(path, CoursewareWebLink.returnTo("https://h.example/studip/", path))
        assertEquals(path, CoursewareWebLink.returnTo("https://h.example", path))
        assertNull(CoursewareWebLink.returnTo(null, path))
        assertNull(CoursewareWebLink.returnTo("not a url", path))
    }

    @Test
    fun `no web address from unusable ids or bases`() {
        assertNull(CoursewareWebLink.pagePath("1/2", "abc", "4"))
        assertNull(CoursewareWebLink.pagePath("1", "a&b=c", "4"))
        assertNull(CoursewareWebLink.pagePath("1", "abc", "x"))
        val unitOnly = CoursewareWebLink.pagePath("1", "abc", null)
        assertEquals("dispatch.php/course/courseware/courseware/1?cid=abc", unitOnly)
        assertNull(CoursewareWebLink.pageUrl(null, "x"))
        assertNull(CoursewareWebLink.pageUrl("javascript:x", "x"))
        assertNull(CoursewareWebLink.pageUrl("https://u:p@h.example/", "x"))
    }

    @Test
    fun `the registry gates the feature`() {
        assertFalse(CoursewareCapability.isEnabled(null))
        assertFalse(CoursewareCapability.isEnabled(org(emptySet())))
        assertTrue(CoursewareCapability.isEnabled(org(setOf("courseware"))))
    }

    @Test
    fun `failure classes`() {
        assertTrue(CoursewareFailure.Offline.allowsStale)
        assertTrue(CoursewareFailure.Server.allowsStale)
        assertTrue(CoursewareFailure.Rejected.allowsStale)
        assertFalse(CoursewareFailure.Unauthorized.allowsStale)
        assertFalse(CoursewareFailure.Forbidden.allowsStale)
        assertTrue(CoursewareFailure.Forbidden.withdrawsAccess)
        assertTrue(CoursewareFailure.NotFound.withdrawsAccess)
        assertFalse(CoursewareFailure.Server.withdrawsAccess)
    }

    private fun org(features: Set<String>) = Organization(
        id = "o",
        displayName = "O",
        shortTitle = "O",
        host = "studip.example.org",
        oauth2AuthorizeUrl = "",
        oauth2TokenUrl = "",
        oauth2ClientId = "",
        oauth2RedirectUri = "",
        iconUrl = null,
        webHomeUrl = null,
        features = features,
    )
}
