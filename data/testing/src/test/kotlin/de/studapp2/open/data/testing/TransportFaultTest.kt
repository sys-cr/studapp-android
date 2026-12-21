// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiException
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.IOException

/**
 * The fault helpers themselves: a helper that quietly answered 200 would make
 * every "survives every fault" test pass without testing anything.
 */
class TransportFaultTest {

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `every fault makes a real client call fail`(fault: TransportFault) = runTest {
        val server = FaultyServer(fault)

        val error = thrownUnder(fault) { server.client().fetchOne("/courses/c1") { it.id } }

        assertNotNull(error, "$fault must not look like success")
        assertTrue(server.faulted > 0, "$fault never reached the server")
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a fault surfaces as JsonApiException or IOException, nothing else`(fault: TransportFault) = runTest {
        // Callers catch exactly these two; an unreadable 200 escaping as a
        // serialization exception would crash them.
        val error = thrownUnder(fault) { faultyJsonApiClient(fault).fetchOne("/courses/c1") { it.id } }

        if (fault.isTransport || fault.status in 200..299) {
            assertTrue(error is IOException, "$fault threw $error")
        } else {
            assertEquals(fault.status, (error as? JsonApiException)?.httpStatus, "$fault threw $error")
        }
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `the user lookup stays healthy so a service reaches its route`(fault: TransportFault) = runTest {
        assertEquals(FaultyServer.DEFAULT_USER_ID, faultyJsonApiClient(fault).currentUserId())
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a mocked client fails like the real one`(fault: TransportFault) = runTest {
        val mock = mockk<JsonApiClient>()
        mock.failWith(fault)

        val fromMock = thrownUnder(fault) { mock.fetchAllWithIncluded("/blubber-threads") }
        val fromReal = thrownUnder(fault) { faultyJsonApiClient(fault).fetchAllWithIncluded("/blubber-threads") }

        assertEquals(fromReal?.javaClass, fromMock?.javaClass)
        assertEquals(FaultyServer.DEFAULT_USER_ID, mock.currentUserId())
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a hostile Retry-After is capped, not waited for`(fault: TransportFault) = runTest {
        val server = FaultyServer(fault)

        thrownUnder(fault) { server.client().fetchOne("/courses/c1") { it.id } }

        assertTrue(server.backoffMillis.all { it <= MAX_BACKOFF_MILLIS }, "backoffs ${server.backoffMillis}")
        if (fault == TransportFault.HUGE_RETRY_AFTER_429) assertTrue(server.backoffMillis.isNotEmpty())
    }

    @Test
    fun `a call that swallows its cancellation is caught`() = runTest {
        val caught = runCatching {
            assertCancellationPropagates { client ->
                runCatching { client.fetchOne("/courses/c1") { it.id } }
            }
        }.exceptionOrNull()

        assertTrue(caught is AssertionError, "got $caught")
    }

    @Test
    fun `a call that lets cancellation through passes`() = runTest {
        assertCancellationPropagates { client -> client.fetchOne("/courses/c1") { it.id } }
    }

    private companion object {
        const val MAX_BACKOFF_MILLIS = 60_000L
    }
}
