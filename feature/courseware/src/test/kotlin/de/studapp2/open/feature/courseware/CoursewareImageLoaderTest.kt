// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** How large a picture may become once decoded. */
class CoursewareImageLoaderTest {
    @Test
    fun `a picture is not much wider than its place`() {
        assertEquals(1, sampleSize(1_080, 1_440, maxWidthPx = 1_080))
        assertEquals(4, sampleSize(4_320, 3_000, maxWidthPx = 1_080))
    }

    @Test
    fun `a tall or huge picture stays within the pixel budget`() {
        listOf(1_000 to 60_000, 2_000 to 60_000, 20_000 to 20_000, 1 to 100_000_000).forEach { (width, height) ->
            val sample = sampleSize(width, height, maxWidthPx = 1_080)
            assertTrue((width / sample).toLong() * (height / sample) <= MAX_PIXELS, "$width x $height")
        }
    }
}
