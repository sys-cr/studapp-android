// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.data.jsonapi.JsonApiServerProblem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** One notice at a time, and the same problem not again right after its "OK". */
class ServerProblemReporterTest {

    private var now = 1_000L
    private val reporter = ServerProblemReporter { now }

    private fun problem(status: Int, code: String? = null, reference: String? = null) =
        JsonApiServerProblem(status, code, reference)

    @Test
    fun `only one notice is open at a time`() {
        reporter.report(problem(500))
        reporter.report(problem(422, "app-connect-invalid"))
        assertEquals(problem(500), reporter.current.value)

        // The second one was never shown, so it may still come up.
        reporter.dismiss()
        reporter.report(problem(422, "app-connect-invalid"))
        assertEquals(problem(422, "app-connect-invalid"), reporter.current.value)
    }

    @Test
    fun `the same status and code stay quiet for fifteen minutes`() {
        reporter.report(problem(500, reference = "0011223344"))
        reporter.dismiss()

        now += ServerProblemReporter.QUIET_MS - 1
        reporter.report(problem(500, reference = "5566778899"))
        assertNull(reporter.current.value)

        now += 1
        reporter.report(problem(500, reference = "5566778899"))
        assertEquals("5566778899", reporter.current.value?.reference)
    }

    @Test
    fun `the end of the session drops the notice and its history`() {
        reporter.report(problem(500))
        reporter.clear()
        assertNull(reporter.current.value)

        reporter.report(problem(500))
        assertEquals(problem(500), reporter.current.value)
    }
}
