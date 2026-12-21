// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class StudIpBodyTest {

    @Test
    fun `a plain body keeps its line breaks and shows tags as text`() {
        assertEquals(
            "Erste Zeile<br>Zweite &lt;b&gt; &amp; mehr",
            StudIpBody.toHtml("Erste Zeile\r\nZweite <b> & mehr"),
        )
    }

    @Test
    fun `a marked body is HTML and stays as it is`() {
        val html = "<!--HTML--><p>Absatz</p>"
        assertEquals(html, StudIpBody.toHtml(html))
        assertEquals(true, StudIpBody.isHtml("  <!-- HTML: Insert text after this line only. --><p>x</p>"))
    }
}
