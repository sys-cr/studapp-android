// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SiteIdsTest {

    @Test
    fun `host of a URL carries the port only when it is not the default`() {
        assertEquals("studip.example.org", SiteIds.fromUrl("https://StudIP.example.org/jsonapi.php/v1"))
        assertEquals("studip.example.org", SiteIds.fromUrl("https://studip.example.org:443/jsonapi.php/v1"))
        assertEquals("studip.example.org:8443", SiteIds.fromUrl("https://studip.example.org:8443/jsonapi.php/v1"))
        assertEquals("localhost:8032", SiteIds.fromUrl("http://localhost:8032/jsonapi.php/v1"))
        assertEquals("localhost", SiteIds.fromUrl("http://localhost:80/jsonapi.php/v1"))
        assertNull(SiteIds.fromUrl(""))
        assertNull(SiteIds.fromUrl("not a url"))
    }

    @Test
    fun `site id and connect request convert both ways`() {
        assertEquals("localhost:8032", SiteIds.of(ConnectRequest("localhost", 8032)))
        assertEquals(ConnectRequest("localhost", 8032), SiteIds.toRequest("localhost:8032"))
        assertEquals(ConnectRequest("studip.example.org"), SiteIds.toRequest("studip.example.org"))
        assertNull(SiteIds.toRequest("localhost:x"))
        assertNull(SiteIds.toRequest(""))
    }

    @Test
    fun `a root site keeps its plain host as id`() {
        val root = ConnectRequest("studip.example.org")
        assertEquals("studip.example.org", root.address)
        assertEquals("studip.example.org", SiteIds.of(root))
        assertEquals(root, SiteIds.toRequest(SiteIds.of(root)))
        assertEquals("studip.example.org", SiteIds.of(ConnectRequest("studip.example.org", code = CODE)))
    }

    @Test
    fun `a site below a path is identified by host, port and base path`() {
        val nested = ConnectRequest("example.org", basePath = "/lehre/Stud.IP_6")
        assertEquals("example.org/lehre/Stud.IP_6", SiteIds.of(nested))
        assertEquals(nested, SiteIds.toRequest("example.org/lehre/Stud.IP_6"))
        val local = ConnectRequest("localhost", 8032, basePath = "/studip")
        assertEquals("localhost:8032/studip", SiteIds.of(local))
        assertEquals(local, SiteIds.toRequest("localhost:8032/studip"))
        // Paths are case-sensitive: another case is another site.
        assertNotEquals(SiteIds.of(nested), SiteIds.of(ConnectRequest("example.org", basePath = "/lehre/stud.ip_6")))
        assertNotEquals(ConnectRequest("example.org"), ConnectRequest("example.org", basePath = "/studip"))
        assertNull(SiteIds.toRequest("example.org/studip/"))
        assertNull(SiteIds.toRequest("example.org/a/../b"))
        assertNull(SiteIds.toRequest("example.org/stud%20ip"))
    }

    @Test
    fun `a request without its code keeps the base path and hides the code`() {
        val request = ConnectRequest("example.org", code = CODE, basePath = "/studip")
        assertEquals(ConnectRequest("example.org", basePath = "/studip"), request.withoutCode())
        assertEquals("ConnectRequest(host=example.org/studip, code=***)", request.toString())
    }

    private companion object {
        const val CODE = "7K2M9QX4T8WZ3RBN6FJ5HCDV0A"
    }
}
