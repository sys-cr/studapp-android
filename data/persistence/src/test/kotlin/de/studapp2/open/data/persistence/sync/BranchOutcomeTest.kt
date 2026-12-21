// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.sync

import de.studapp2.open.data.jsonapi.JsonApiErrorObject
import de.studapp2.open.data.jsonapi.JsonApiException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BranchOutcomeTest {

    private fun apiError(status: Int, detail: String? = null) = JsonApiException(
        httpStatus = status,
        errors = detail?.let { listOf(JsonApiErrorObject(status = "$status", detail = it)) }.orEmpty(),
    )

    @Test
    fun `successful branches produce a complete batch`() = runTest {
        val outcome = BranchOutcome()
        val items = outcome.pull { listOf("a") } + outcome.pull { listOf("b") }

        assertEquals(SyncBatch(listOf("a", "b"), failed = false, deltaRejected = false), outcome.batch(items))
    }

    @Test
    fun `an absent route is an empty successful branch`() = runTest {
        val outcome = BranchOutcome()
        outcome.pull<String> { throw apiError(404) }
        outcome.pull<String> { throw apiError(403) }

        assertFalse(outcome.batch(emptyList<String>()).failed)
    }

    @Test
    fun `absence fails a branch that must exist`() = runTest {
        val outcome = BranchOutcome()
        outcome.pull<String>(tolerateAbsence = false) { throw apiError(404) }

        assertTrue(outcome.batch(emptyList<String>()).failed)
    }

    @Test
    fun `a server error fails the batch without flagging a rejection`() = runTest {
        val outcome = BranchOutcome()
        val items = outcome.pull { listOf("a") } + outcome.pull<String> { throw apiError(500) }

        val batch = outcome.batch(items)
        assertEquals(listOf("a"), batch.items)
        assertTrue(batch.failed)
        assertFalse(batch.deltaRejected)
    }

    @Test
    fun `a refused updated_since filter is flagged as rejection`() = runTest {
        val outcome = BranchOutcome()
        outcome.pull<String> { throw apiError(400, "Filter parameter updated_since is not allowed.") }

        val batch = outcome.batch(emptyList<String>())
        assertTrue(batch.failed)
        assertTrue(batch.deltaRejected)
    }

    @Test
    fun `rejection detection only matches the filter`() {
        assertTrue(apiError(400).isUpdatedSinceRejection())
        assertFalse(apiError(400, "Page parameter limit is not allowed.").isUpdatedSinceRejection())
        assertFalse(apiError(422, "updated_since").isUpdatedSinceRejection())
        assertFalse(IllegalStateException("updated_since").isUpdatedSinceRejection())
    }
}
