// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HtmlTextTest {
    @Test
    fun `entities become their characters, unknown ones stay`() {
        assertEquals("„Übung“ … 5 € &foo;", decodeHtmlEntities("&bdquo;&#220;bung&ldquo; &hellip; 5 &#x20AC; &foo;"))
    }

    @Test
    fun `scripts, styles and comments go, also unclosed ones`() {
        assertEquals("ab", withoutInvisibleHtml("a<script>x()</script><!-- note --><style>p{}</style>b"))
        assertEquals("a", withoutInvisibleHtml("a<!-- never closed <b>"))
    }
}
