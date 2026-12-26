// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlubberMediaPolicyTest {
    private val host = "studip.example.org"

    @Test
    fun `only encrypted connections are loaded`() {
        assertTrue(BlubberMediaPolicy.isLoadable("https://$host/pic.png", host))
        assertFalse(BlubberMediaPolicy.isLoadable("http://$host/pic.png", host))
    }

    @Test
    fun `only the institution's own host is loaded`() {
        assertFalse(BlubberMediaPolicy.isLoadable("https://tracker.example.com/pic.png", host))
        assertFalse(BlubberMediaPolicy.isLoadable("https://evil-$host/pic.png", host))
        assertFalse(BlubberMediaPolicy.isLoadable("https://$host.evil.com/pic.png", host))
    }

    @Test
    fun `credentials in the address disqualify a picture`() {
        assertFalse(BlubberMediaPolicy.isLoadable("https://user:secret@$host/pic.png", host))
    }

    @Test
    fun `only complete web addresses open outside the app`() {
        assertTrue(BlubberMediaPolicy.isOpenable("https://pictures.example.org/pic.png"))
        assertTrue(BlubberMediaPolicy.isOpenable("http://pictures.example.org/pic.png"))
        val others = listOf(
            "tel:0123",
            "intent://scan/#Intent;scheme=zxing;end",
            "content://de.example/private",
            "javascript:alert(1)",
            "/sendfile.php?file_id=1",
            "https://user:secret@example.org/pic.png",
            "https:",
        )
        others.forEach { assertFalse(BlubberMediaPolicy.isOpenable(it), it) }
    }

    @Test
    fun `a message shows at most four pictures`() {
        val html = (1..6).joinToString("") { """<p><img src="https://$host/$it.png"></p>""" }
        assertEquals(BlubberMediaPolicy.MAX_IMAGES_PER_MESSAGE, BlubberMediaPolicy.imageSources(html).size)
    }

    @Test
    fun `the ampersand entity in a picture address is decoded`() {
        val html = """<img src="https://$host/pic.png?a=1&amp;b=2">"""
        assertEquals(listOf("https://$host/pic.png?a=1&b=2"), BlubberMediaPolicy.imageSources(html))
    }

    @Test
    fun `the same picture twice counts once`() {
        val html = """<img src="https://$host/a.png"><img src="https://$host/a.png">"""
        assertEquals(1, BlubberMediaPolicy.imageSources(html).size)
    }
}
