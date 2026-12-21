// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BlubberMarkupTest {
    @Test
    fun `the rendering wrapper is removed`() {
        val html = """<div class="formatted-content ck-content"><p>Hallo</p></div>"""
        assertEquals("<p>Hallo</p>", BlubberMarkup.body(html))
    }

    @Test
    fun `a body without the wrapper is kept as it is`() {
        assertEquals("<p>Hallo</p>", BlubberMarkup.body("<p>Hallo</p>"))
    }

    @Test
    fun `an empty body reads as none`() {
        assertNull(BlubberMarkup.body(null))
        assertNull(BlubberMarkup.body("""<div class="formatted-content">   </div>"""))
    }

    @Test
    fun `plain text drops the markup and keeps the words apart`() {
        val html = "<p>Erste Zeile</p><p>Zweite <strong>Zeile</strong></p>"
        assertEquals("Erste Zeile Zweite Zeile", BlubberMarkup.plainText(html))
    }

    @Test
    fun `plain text decodes the predefined entities`() {
        assertEquals("a < b & c > d", BlubberMarkup.plainText("a &lt; b &amp; c &gt; d"))
    }
}
