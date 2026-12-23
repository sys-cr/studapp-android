// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** The file icons of the web view: the tile of the files area as a self-contained SVG. */
class FileTypeIconSvgTest {
    private val background = Color(0xFFE8EEF7)
    private val tint = Color(0xFF1F4E8C)

    @Test
    fun aMaterialIconBecomesItsTile() {
        val svg = FileTypeIconSvg.svg(FileTypeBucket.IMAGE, background, tint)

        assertTrue(svg.startsWith("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 32 32\">"))
        assertTrue("<rect width=\"32\" height=\"32\" rx=\"8\" fill=\"#E8EEF7\"/>" in svg)
        // 18 of 32 for the 24-unit Material glyph, centred.
        assertTrue("<g fill=\"#1F4E8C\" transform=\"translate(7 7) scale(0.75)\">" in svg)
        assertTrue(Regex("<path d=\"M[0-9]").containsMatchIn(svg))
        assertTrue("NaN" !in svg && "," !in svg.substringAfter("<path"))
    }

    @Test
    fun aPdfUsesTheStudipGlyph() {
        val svg = FileTypeIconSvg.svg(FileTypeBucket.PDF, background, tint)

        assertTrue("scale(1.125)" in svg)
        assertEquals(1, Regex("fill-rule=\"evenodd\"").findAll(svg).count())
        assertEquals(3, Regex("<path ").findAll(svg).count())
    }

    @Test
    fun theDataAddressCarriesTheSvgAndNothingRemote() {
        val address = FileTypeIconSvg.dataAddress("", background, tint)
        val prefix = "data:image/svg+xml;base64,"

        assertTrue(address.startsWith(prefix))
        val svg = String(Base64.getDecoder().decode(address.removePrefix(prefix)), Charsets.UTF_8)
        assertEquals(FileTypeIconSvg.svg(FileTypeBucket.GENERIC, background, tint), svg)
        assertTrue("href" !in svg && "url(" !in svg)
    }
}
