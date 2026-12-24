// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class CoursewareRepositoryTest {

    private class FakeSource : CoursewareSource {
        var routes: Set<String>? = CoursewareCapability.REQUIRED_ROUTES
        var failure: CoursewareFailure? = null
        var treeAnswer: CoursewareTreeAnswer? = null
        val calls = mutableListOf<String>()
        val etags = mutableListOf<String?>()

        private fun check() = failure?.let { throw CoursewareException(it) }

        override suspend fun routes(): Set<String>? {
            calls += "routes"
            check()
            return routes
        }

        override suspend fun units(courseId: String): List<CoursewareUnit> {
            calls += "units"
            check()
            return CoursewareFixtures.units()
        }

        override suspend fun tree(unit: CoursewareUnit, etag: String?): CoursewareTreeAnswer {
            calls += "tree"
            etags += etag
            check()
            return treeAnswer ?: CoursewareTreeAnswer.Changed(CoursewareFixtures.tree(), "W/\"1\"")
        }

        override suspend fun page(elementId: String): CoursewarePage {
            calls += "page"
            check()
            return CoursewareFixtures.page("element-$elementId.json")
        }

        override suspend fun file(fileId: String): CoursewareFileInfo {
            calls += "file"
            check()
            return CoursewareFileInfo(fileId, "a.pdf", "application/pdf", 1, 0, true)
        }
    }

    private var now = 1_000_000L
    private val source = FakeSource()
    private val cache = CoursewareSessionCache()
    private val logs = mutableListOf<String>()
    private val repository = CoursewareRepository(source, cache, "org", clock = { now }, log = { logs += it })

    @Test
    fun `units stay current for 15 minutes`() = runTest {
        assertTrue(repository.units("c") is CoursewareResult.Fresh)
        now += CoursewareSessionCache.UNITS_TTL_MILLIS - 1
        assertTrue(repository.units("c") is CoursewareResult.Fresh)
        assertEquals(1, source.calls.count { it == "units" })
        now += 2
        repository.units("c")
        assertEquals(2, source.calls.count { it == "units" })
    }

    @ParameterizedTest
    @EnumSource(CoursewareFailure::class, names = ["Offline", "Server", "Rejected"])
    fun `transport, server and refused answers show the session's page as stale`(failure: CoursewareFailure) = runTest {
        repository.page("2")
        source.failure = failure
        val result = repository.page("2")
        assertTrue(result is CoursewareResult.Stale)
        assertEquals(failure, (result as CoursewareResult.Stale).failure)
    }

    @Test
    fun `without an earlier answer a failure is an error`() = runTest {
        source.failure = CoursewareFailure.Offline
        assertEquals(CoursewareResult.Failed(CoursewareFailure.Offline), repository.page("2"))
    }

    @Test
    fun `401 never shows the old state and keeps nothing removed`() = runTest {
        repository.page("2")
        source.failure = CoursewareFailure.Unauthorized
        assertEquals(CoursewareResult.Failed(CoursewareFailure.Unauthorized), repository.page("2"))
    }

    @ParameterizedTest
    @EnumSource(CoursewareFailure::class, names = ["Forbidden", "NotFound"])
    fun `403 and 404 remove the page and the tree`(failure: CoursewareFailure) = runTest {
        val unit = CoursewareFixtures.units()[0]
        repository.page("2")
        repository.tree(unit)
        source.failure = failure
        assertEquals(CoursewareResult.Failed(failure), repository.page("2"))
        assertEquals(CoursewareResult.Failed(failure), repository.tree(unit))
        source.failure = CoursewareFailure.Offline
        assertTrue(repository.page("2") is CoursewareResult.Failed)
        assertTrue(repository.tree(unit) is CoursewareResult.Failed)
    }

    @Test
    fun `the tree is revalidated with its etag and a 304 reuses it`() = runTest {
        val unit = CoursewareFixtures.units()[0]
        val first = repository.tree(unit).valueOrNull
        source.treeAnswer = CoursewareTreeAnswer.NotModified
        val second = repository.tree(unit).valueOrNull

        assertEquals(listOf(null, "W/\"1\""), source.etags)
        assertSame(first, second)
    }

    @Test
    fun `a 304 without a held tree asks again without etag`() = runTest {
        val unit = CoursewareFixtures.units()[0]
        source.treeAnswer = CoursewareTreeAnswer.NotModified
        assertTrue(repository.tree(unit) is CoursewareResult.Failed)
        assertEquals(listOf(null, null), source.etags)
    }

    @Test
    fun `the page cache keeps the last 30 pages`() = runTest {
        val fakeCache = CoursewareSessionCache()
        var offline = false
        val many = CoursewareRepository(
            object : CoursewareSource by source {
                override suspend fun page(elementId: String): CoursewarePage {
                    if (offline) throw CoursewareException(CoursewareFailure.Offline)
                    return CoursewareFixtures.page("element-2.json")
                }
            },
            fakeCache,
            "org",
        )
        (1..31).forEach { many.page(it.toString()) }
        offline = true
        assertTrue(many.page("1") is CoursewareResult.Failed)
        assertTrue(many.page("31") is CoursewareResult.Stale)
    }

    @Test
    fun `routes are asked once, a missing route hides the feature and logs without data`() = runTest {
        source.routes = setOf("GET /courses/{id}/courseware-units")
        assertFalse(repository.routesPresent())
        assertFalse(repository.routesPresent())
        assertEquals(1, source.calls.count { it == "routes" })
        assertEquals(listOf("courseware: required route missing, feature hidden"), logs)
    }

    @Test
    fun `an unreadable route listing does not hide the feature`() = runTest {
        source.routes = null
        assertTrue(repository.routesPresent())
        source.failure = CoursewareFailure.Server
        assertTrue(repository.routesPresent())
    }

    @Test
    fun `invalid ids never reach the source`() = runTest {
        assertTrue(repository.page("../1") is CoursewareResult.Failed)
        assertTrue(repository.file("x") is CoursewareResult.Failed)
        assertTrue(source.calls.isEmpty())
        assertTrue(repository.file("c86a2f0fcf5e9418296413f3d37aa5e5") is CoursewareResult.Fresh)
    }

    @Test
    fun `clear forgets every site`() = runTest {
        repository.page("2")
        cache.clear()
        source.failure = CoursewareFailure.Offline
        assertTrue(repository.page("2") is CoursewareResult.Failed)
    }

    @Test
    fun `logs carry the failure kind only`() = runTest {
        source.failure = CoursewareFailure.Server
        repository.page("2")
        assertEquals(listOf("courseware: request failed (Server)"), logs)
    }
}
