// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SiteUrlsTest {

    @Test
    fun `a web page of a site under a subpath keeps the subpath`() {
        assertEquals(
            "https://uni.example/studip/dispatch.php/course/details/index?cid=c1",
            SiteUrls.webUrl(SUBPATH_BASE, "dispatch.php/course/details/index?cid=c1"),
        )
    }

    @Test
    fun `a web page of a site at the root sits directly below the host`() {
        assertEquals(
            "https://studip.example.org/dispatch.php/course/details/index?cid=c1",
            SiteUrls.webUrl(ROOT_BASE, "dispatch.php/course/details/index?cid=c1"),
        )
        assertEquals(
            "https://hs.example:8443/dispatch.php/start",
            SiteUrls.webUrl("https://hs.example:8443/jsonapi.php/v1", "/dispatch.php/start"),
        )
    }

    @Test
    fun `a base url without a host has no web pages`() {
        assertNull(SiteUrls.webUrl("not a url", "dispatch.php/start"))
        assertNull(SiteUrls.webUrl("/jsonapi.php/v1", "dispatch.php/start"))
        assertNull(SiteUrls.root(""))
    }

    @Test
    fun `the origin names scheme, host and effective port`() {
        assertEquals("https://studip.example.org:443", SiteUrls.origin("https://STUDIP.example.org/x"))
        assertEquals("http://localhost:8032", SiteUrls.origin("http://localhost:8032/"))
        assertEquals("http://h.example:80", SiteUrls.origin("http://h.example"))
        assertNull(SiteUrls.origin("ftp://h.example/"))
        assertNull(SiteUrls.origin("https://user@h.example/"))
        assertNull(SiteUrls.origin("https://h.example/a b"))
    }

    @Test
    fun `a web page of the site is accepted, however its host is spelled`() {
        for (url in listOf(
            "https://studip.example.org/plugins.php/appconnect/web/enter#abc",
            "https://STUDIP.Example.ORG/plugins.php/appconnect/web/enter#abc",
            "https://studip.example.org:443/plugins.php/appconnect/web/enter#abc",
        )) {
            assertTrue(SiteUrls.isWebPageOfSite(url, ROOT_BASE), url)
        }
    }

    @Test
    fun `a web page on another origin is refused`() {
        for (url in listOf(
            "https://studip.example.org:8443/plugins.php/appconnect/web/enter",
            "http://studip.example.org/plugins.php/appconnect/web/enter",
            "https://sso.example.org/plugins.php/appconnect/web/enter",
            "https://evil.example/plugins.php/appconnect/web/enter",
            "https://user@studip.example.org/plugins.php/appconnect/web/enter",
            "not a url",
        )) {
            assertFalse(SiteUrls.isWebPageOfSite(url, ROOT_BASE), url)
        }
    }

    @Test
    fun `a site on its own port accepts only that port`() {
        val base = "https://hs.example:8443/jsonapi.php/v1"
        assertTrue(SiteUrls.isWebPageOfSite("https://hs.example:8443/dispatch.php/start", base))
        assertFalse(SiteUrls.isWebPageOfSite("https://hs.example/dispatch.php/start", base))
    }

    @Test
    fun `on a site under a subpath only pages inside it are accepted`() {
        assertTrue(SiteUrls.isWebPageOfSite("https://uni.example/studip/plugins.php/x", SUBPATH_BASE))
        assertTrue(SiteUrls.isWebPageOfSite("https://uni.example/studip", SUBPATH_BASE))
        for (url in listOf(
            "https://uni.example/plugins.php/x",
            "https://uni.example/other/studip/plugins.php/x",
            "https://uni.example/studip-evil/plugins.php/x",
            "https://uni.example/studip/../other/plugins.php/x",
            "https://uni.example/studip/%2e%2e/other/plugins.php/x",
            "https://uni.example",
        )) {
            assertFalse(SiteUrls.isWebPageOfSite(url, SUBPATH_BASE), url)
        }
    }

    @Test
    fun `a webcal address on the site's host and the default port is accepted`() {
        for (url in listOf(
            "webcal://studip.example.org/dispatch.php/ical/index/Ab3xY9p2",
            "webcal://studip.example.org:443/dispatch.php/ical/index/Ab3xY9p2",
            "webcal://STUDIP.example.org/dispatch.php/ical/index/Ab3xY9p2",
            "webcals://studip.example.org/dispatch.php/ical/index/Ab3xY9p2",
        )) {
            assertTrue(SiteUrls.isWebcalOfSite(url, ROOT_BASE), url)
        }
    }

    @Test
    fun `a webcal address on another port, host or scheme is refused`() {
        for (url in listOf(
            "webcal://studip.example.org:8443/dispatch.php/ical/index/Ab3xY9p2",
            "webcal://studip.example.org:80/dispatch.php/ical/index/Ab3xY9p2",
            "webcal://evil.example/dispatch.php/ical/index/Ab3xY9p2",
            "webcal://user@studip.example.org/dispatch.php/ical/index/Ab3xY9p2",
            "http://studip.example.org/dispatch.php/ical/index/Ab3xY9p2",
            "webcal:///dispatch.php/ical/index/Ab3xY9p2",
            "",
        )) {
            assertFalse(SiteUrls.isWebcalOfSite(url, ROOT_BASE), url)
        }
        assertFalse(SiteUrls.isWebcalOfSite("webcal://studip.example.org/feed", "no host"))
    }

    private companion object {
        const val ROOT_BASE = "https://studip.example.org/jsonapi.php/v1/"
        const val SUBPATH_BASE = "https://uni.example/studip/jsonapi.php/v1"
    }
}
