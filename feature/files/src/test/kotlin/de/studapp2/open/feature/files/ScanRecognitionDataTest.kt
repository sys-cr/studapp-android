// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The recognition data has to be in the app package; nothing downloads it. */
@RunWith(RobolectricTestRunner::class)
class ScanRecognitionDataTest {

    @Test
    fun `every language the recognition asks for is shipped with the app`() {
        val assets = RuntimeEnvironment.getApplication().assets
        assertEquals(listOf("deu.traineddata", "eng.traineddata"), RECOGNITION_DATA)
        RECOGNITION_DATA.forEach { name ->
            val size = assets.open("$TESSDATA_DIR/$name").use { it.readBytes().size }
            assertTrue("$name is $size bytes", size > 1_000_000)
        }
    }
}
