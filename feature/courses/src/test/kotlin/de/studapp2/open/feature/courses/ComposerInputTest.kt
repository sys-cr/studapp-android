// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.runtime.saveable.SaverScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** What was typed into the composer outlives a rotation. */
class ComposerInputTest {

    @Test
    fun `entered text and expiry come back after recreation`() {
        val input = ComposerInput(null).apply {
            title = "Klausur"
            body = "Raum 12"
            hasExpiry = true
            expiresAtMillis = 1_800_000_000_000L
        }
        val saver = ComposerInput.saver(null)

        val saved = with(saver) { SaverScope { true }.save(input) }
        val restored = saver.restore(checkNotNull(saved))!!

        assertEquals("Klausur", restored.title)
        assertEquals("Raum 12", restored.body)
        assertTrue(restored.hasExpiry)
        assertEquals(1_800_000_000_000L, restored.expiresAtMillis)
        assertTrue(restored.hasChanges())
    }
}
