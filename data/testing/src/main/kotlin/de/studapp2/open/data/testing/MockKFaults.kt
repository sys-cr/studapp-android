// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiResourceObject
import io.mockk.coEvery
import io.mockk.every
import java.io.InputStream

/**
 * Makes every network call of a MockK-mocked [JsonApiClient] fail with [fault]
 * (`/users/me` still resolves to [userId]). Returns the server behind it.
 *
 * The stubs do not guess what the failure looks like: they delegate to a real
 * client on a [FaultyServer], so a fail-soft method (`postForJsonObject`,
 * `uploadMultipart` …) stays fail-soft and a throwing one throws exactly what
 * production would. Stubs set afterwards win, so a test can keep single calls
 * healthy.
 */
@Suppress("LongMethod") // One stub per public network method; splitting hides the list.
fun JsonApiClient.failWith(fault: TransportFault, userId: String = FaultyServer.DEFAULT_USER_ID): FaultyServer {
    val server = FaultyServer(fault, userId)
    val real = server.client()
    val mock = this
    every { mock.baseUrl } returns real.baseUrl
    every { mock.pageSize() } answers { real.pageSize() }
    every { mock.demotePageSize(any()) } answers { real.demotePageSize(firstArg()) }
    coEvery { mock.currentToken() } coAnswers { real.currentToken() }
    coEvery { mock.currentUser(any()) } coAnswers { real.currentUser(firstArg()) }
    coEvery { mock.currentUserId() } coAnswers { real.currentUserId() }
    coEvery { mock.withNegotiatedPageSize<Any?>(any(), any()) } coAnswers {
        real.withNegotiatedPageSize(firstArg(), secondArg())
    }
    every { mock.paginate<Any?>(any(), any(), any(), any()) } answers {
        real.paginate(arg(0), arg(1), arg(2), arg<(JsonApiResourceObject) -> Any?>(3))
    }
    coEvery { mock.fetchAllWithIncluded(any(), any(), any(), any()) } coAnswers {
        real.fetchAllWithIncluded(arg(0), arg(1), arg(2), arg(3))
    }
    coEvery { mock.fetchPageWithIncluded(any(), any(), any()) } coAnswers {
        real.fetchPageWithIncluded(arg(0), arg(1), arg(2))
    }
    coEvery { mock.fetchOneWithIncluded(any(), any()) } coAnswers { real.fetchOneWithIncluded(arg(0), arg(1)) }
    coEvery { mock.fetchList<Any?>(any(), any(), any()) } coAnswers {
        real.fetchList(arg(0), arg(1), arg<(JsonApiResourceObject) -> Any?>(2))
    }
    coEvery { mock.fetchOne<Any?>(any(), any()) } coAnswers {
        real.fetchOne(arg(0), arg<(JsonApiResourceObject) -> Any?>(1))
    }
    coEvery { mock.getJsonObject(any(), any()) } coAnswers { real.getJsonObject(arg(0), arg(1)) }
    coEvery { mock.patchAttributes(any(), any(), any(), any()) } coAnswers {
        real.patchAttributes(arg(0), arg(1), arg(2), arg(3))
    }
    coEvery { mock.patchAttributeValues(any(), any(), any(), any()) } coAnswers {
        real.patchAttributeValues(arg(0), arg(1), arg(2), arg(3))
    }
    coEvery { mock.postJson(any(), any()) } coAnswers { real.postJson(arg(0), arg(1)) }
    coEvery { mock.postForResource<Any?>(any(), any(), any()) } coAnswers {
        real.postForResource(arg(0), arg(1), arg<(JsonApiResourceObject) -> Any?>(2))
    }
    coEvery { mock.postForJsonObject(any(), any()) } coAnswers { real.postForJsonObject(arg(0), arg(1)) }
    coEvery { mock.delete(any()) } coAnswers { real.delete(arg(0)) }
    coEvery { mock.writeRelationship(any(), any(), any(), any()) } coAnswers {
        real.writeRelationship(arg(0), arg(1), arg(2), arg(3))
    }
    coEvery { mock.uploadMultipart(any(), any(), any(), any(), any()) } coAnswers {
        real.uploadMultipart(arg(0), arg(1), arg(2), arg(3), arg<() -> InputStream>(4))
    }
    return server
}
