// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import de.studapp2.open.ui.theme.Rgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Inline colours of Stud.IP HTML on the app's dark page; the same cases as on iOS. */
class HtmlDarkColorsTest {
    private fun colour(style: String, property: String): Rgb {
        val declaration = style.split(';').first { it.startsWith("$property:") }
        return requireNotNull(CssColor.parse(declaration.removePrefix("$property:"))).rgb
    }

    @Test
    fun `a dark blue heading becomes a light blue`() {
        val adapted = colour(HtmlDarkColors.adaptedDeclarations("color:#2e4a7c;"), "color")
        assertTrue(adapted.contrastRatio(HtmlDarkColors.PAGE) >= 4.5)
        assertTrue("the hue stays blue", adapted.b > adapted.r)
    }

    @Test
    fun `a pale cell background becomes dark under light text`() {
        val style = HtmlDarkColors.adaptedDeclarations("background-color:rgb(230, 240, 255)")
        val adapted = colour(style, "background-color")
        assertTrue(adapted.contrastRatio(HtmlDarkColors.TEXT) >= 4.5)
    }

    @Test
    fun `readable colours and other declarations stay as written`() {
        assertEquals("color:#ffcc00", HtmlDarkColors.adaptedDeclarations("color:#ffcc00"))
        val layout = "width:87.13%;border-style:none;"
        assertEquals(layout, HtmlDarkColors.adaptedDeclarations(layout))
        assertEquals(
            "background:url(x.png) no-repeat",
            HtmlDarkColors.adaptedDeclarations("background:url(x.png) no-repeat"),
        )
    }

    @Test
    fun `alpha and short hex are kept`() {
        assertTrue(HtmlDarkColors.adaptedDeclarations("color: rgba(0, 0, 0, 0.5)").endsWith(",0.5)"))
        assertEquals("#aabbcc", CssColor.parse("#abc")?.css)
        assertNull(CssColor.parse("rgb(300, 0, 0)"))
        assertNull(CssColor.parse("red"))
    }

    @Test
    fun `only style attributes change`() {
        assertEquals(
            "<p class=\"color:#000000\" style=\"color:#ffffff\">color:#000000</p>",
            HtmlDarkColors.adapted("<p class=\"color:#000000\" style=\"color:#000000\">color:#000000</p>"),
        )
    }

    @Test
    fun `inverted lightness keeps the hue`() {
        val navy = Rgb(0.1, 0.2, 0.5)
        val flipped = navy.withInvertedLightness()
        assertTrue(flipped.relativeLuminance > navy.relativeLuminance)
        assertTrue(flipped.b > flipped.r)
        assertEquals(Rgb(1.0, 1.0, 1.0), Rgb(0.0, 0.0, 0.0).withInvertedLightness())
    }

    @Test
    fun markupQuotedInTextStays() {
        val shown = "<pre>&lt;p style=\"color:#000080\"&gt; style=\"</pre>"
        assertEquals(
            shown + "<p style=\"color:#ffffff\">a</p>",
            HtmlDarkColors.adapted(shown + "<p style=\"color:#000000\">a</p>"),
        )
        val alt = "<img alt=\"a style=\" src=\"x\">"
        assertEquals(alt, HtmlDarkColors.adapted(alt))
    }
}
