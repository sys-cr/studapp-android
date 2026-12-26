// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import de.studapp2.open.core.domain.HiddenAuthor
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HiddenSinceTest {
    @Test
    fun `the stored seconds are read as seconds`() {
        val person = HiddenAuthor("org", "a1", "Alex Example", hiddenAt = 1_796_115_600L)

        val shown = hiddenSince(person)

        assertTrue(shown.contains("2026"), shown)
    }
}
