// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SingleTaskTest {

    @Test
    fun `a second tap while the first is under way starts nothing, a later one does`() = runTest {
        var started = 0
        val handover = SingleTask(this)
        repeat(2) {
            handover.launch {
                started++
                delay(100)
            }
        }
        testScheduler.advanceUntilIdle()
        assertEquals(1, started)

        handover.launch { started++ }
        testScheduler.advanceUntilIdle()
        assertEquals(2, started)
    }
}
