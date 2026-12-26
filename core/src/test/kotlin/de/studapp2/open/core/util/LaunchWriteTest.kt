// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.util

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import java.io.IOException

class LaunchWriteTest {
    @Test
    fun `a write that fails ends neither its job nor the scope with an error`() = runTest {
        val job = launchWrite { throw IOException("disk full") }
        job.join()
        assertFalse(job.isCancelled)
    }
}
