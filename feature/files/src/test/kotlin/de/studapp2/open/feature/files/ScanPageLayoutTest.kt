// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** A photographed page is centred on A4, never stretched, never cut off. */
class ScanPageLayoutTest {

    @Test
    fun `a photo slimmer than A4 fills the page height inside the margin`() {
        val place = placeOnA4(imageWidth = 1000, imageHeight = 2000)

        assertEquals(A4_HEIGHT_PT - 48f, place.height, 0.01f)
        assertEquals(0.5f, place.width / place.height, 0.001f)
        assertEquals((A4_WIDTH_PT - place.width) / 2f, place.left, 0.01f)
    }

    @Test
    fun `a typical 3 by 4 camera photo is wider than A4 and fills the width`() {
        val place = placeOnA4(imageWidth = 3000, imageHeight = 4000)

        assertEquals(A4_WIDTH_PT - 48f, place.width, 0.01f)
        assertEquals(0.75f, place.width / place.height, 0.001f)
        assertEquals((A4_HEIGHT_PT - place.height) / 2f, place.top, 0.01f)
    }

    @Test
    fun `a landscape photo fills the page width and stays centred vertically`() {
        val place = placeOnA4(imageWidth = 4000, imageHeight = 3000)

        assertEquals(A4_WIDTH_PT - 48f, place.width, 0.01f)
        assertEquals((A4_HEIGHT_PT - place.height) / 2f, place.top, 0.01f)
    }

    @Test
    fun `no photo reaches past the margin`() {
        listOf(1 to 1, 10 to 5000, 5000 to 10, 3024 to 4032).forEach { (w, h) ->
            val place = placeOnA4(w, h)
            assertTrue("$w x $h", place.left >= 23.99f && place.top >= 23.99f)
            assertTrue("$w x $h", place.left + place.width <= A4_WIDTH_PT - 23.99f)
            assertTrue("$w x $h", place.top + place.height <= A4_HEIGHT_PT - 23.99f)
        }
    }

    @Test
    fun `camera orientation turns into the clockwise rotation it asks for`() {
        assertEquals(0, rotationDegrees(ExifInterface.ORIENTATION_NORMAL))
        assertEquals(90, rotationDegrees(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180, rotationDegrees(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270, rotationDegrees(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(0, rotationDegrees(ExifInterface.ORIENTATION_UNDEFINED))
    }
}
