// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareException
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewarePage
import de.studapp2.open.core.domain.courseware.CoursewarePurpose
import de.studapp2.open.core.domain.courseware.CoursewareRepository
import de.studapp2.open.core.domain.courseware.CoursewareResult
import de.studapp2.open.core.domain.courseware.CoursewareSessionCache
import de.studapp2.open.core.domain.courseware.CoursewareSource
import de.studapp2.open.core.repository.FileTreeSyncSession
import de.studapp2.open.data.jsonapi.JsonApiClientProvider
import de.studapp2.open.data.jsonapi.JsonApiServerProblem
import de.studapp2.open.data.persistence.repository.EnrolledCourseIdsCache
import de.studapp2.open.data.persistence.repository.MessageReadMarks
import de.studapp2.open.data.sync.forum.OpenForumReplies
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Courseware lives in memory only; sign-out must leave none of it behind. */
class SessionMemoryCachesTest {

    @Test
    fun `the teardown's memory step forgets Courseware`() = runTest {
        val source = mockk<CoursewareSource>()
        val element = CoursewareElement("2", "Seite", 0, "1", true, CoursewarePurpose.Content)
        coEvery { source.page("2") } returns CoursewarePage(element, emptyList())
        val cache = CoursewareSessionCache()
        val repository = CoursewareRepository(source, cache, "org")
        repository.page("2")
        coEvery { source.page("2") } throws CoursewareException(CoursewareFailure.Offline)
        assertTrue(repository.page("2") is CoursewareResult.Stale)

        SessionMemoryCaches(
            jsonApiClients = JsonApiClientProvider { _, _ -> error("not built") },
            fileTreeSession = FileTreeSyncSession(),
            enrolledCourseIds = EnrolledCourseIdsCache(),
            courseware = cache,
            serverProblems = ServerProblemReporter { 0L },
            messageReadMarks = MessageReadMarks(),
            openForumReplies = OpenForumReplies(),
        ).clear()

        assertTrue(repository.page("2") is CoursewareResult.Failed)
    }

    @Test
    fun `the teardown's memory step drops an open problem notice`() {
        val problems = ServerProblemReporter { 0L }
        problems.report(JsonApiServerProblem(status = 500, code = null, reference = "0011223344"))

        SessionMemoryCaches(
            jsonApiClients = JsonApiClientProvider { _, _ -> error("not built") },
            fileTreeSession = FileTreeSyncSession(),
            enrolledCourseIds = EnrolledCourseIdsCache(),
            courseware = CoursewareSessionCache(),
            serverProblems = problems,
            messageReadMarks = MessageReadMarks(),
            openForumReplies = OpenForumReplies(),
        ).clear()

        assertNull(problems.current.value)
    }
}
