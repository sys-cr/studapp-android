// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlForTextTest {
    @Test
    fun `pictures go and table cells and rows stay apart`() {
        val html = "<p>Ab<img src=\"data:x\" alt=\"Bild\"></p>" +
            "<table><tr><td>A</td><th>B</th></tr><tr><TD>C</TD></tr></table>"

        assertEquals("<p>Ab</p><table><tr><td>A <th>B <br><tr><TD>C <br></table>", htmlForText(html))
    }
}
