// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.repository.FileTreeSyncSession
import de.studapp2.open.core.repository.PERSONAL_FILES_COURSE_ID
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.FileDao
import de.studapp2.open.data.persistence.entity.FileRefEntity
import de.studapp2.open.data.persistence.entity.FolderEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Collections

/**
 * Both Stud.IP range routes answer recursively: `/courses/{id}/folders` lists a
 * course's folders at every depth and `/courses/{id}/file-refs` every one of its
 * files, each naming the folder it sits in. The crawl must not treat the folder
 * route as if it returned only top-level folders (filing every one of them as a
 * root and then walking folder by folder).
 */
class CourseFileTreeSyncTest {

    private val vndApi = "application/vnd.api+json"
    private val requests: MutableList<HttpRequestData> = Collections.synchronizedList(mutableListOf())

    /** Top folder, one child, one grandchild – and one the account cannot read. */
    private val folders = """
        {"data":[
          {"id":"top","type":"folders","attributes":{"name":"Course files"},
           "relationships":{"parent":{"data":null}}},
          {"id":"slides","type":"folders","attributes":{"name":"Slides"},
           "relationships":{"parent":{"data":{"type":"folders","id":"top"}}}},
          {"id":"week1","type":"folders","attributes":{"name":"Week 1"},
           "relationships":{"parent":{"data":{"type":"folders","id":"slides"}}}}
        ],"links":{"next":null}}
    """.trimIndent()

    private val fileRefs = """
        {"data":[
          {"id":"f-top","type":"file-refs","attributes":{"name":"Syllabus.pdf"},
           "relationships":{"parent":{"data":{"type":"folders","id":"top"}}}},
          {"id":"f-deep","type":"file-refs","attributes":{"name":"Lecture.pdf"},
           "relationships":{"parent":{"data":{"type":"folders","id":"week1"}}}},
          {"id":"f-hidden","type":"file-refs","attributes":{"name":"Solutions.pdf"},
           "relationships":{"parent":{"data":{"type":"folders","id":"locked"}}}}
        ],"links":{"next":null}}
    """.trimIndent()

    private fun client(status: HttpStatusCode = HttpStatusCode.OK, next: String = "null"): JsonApiClient {
        val engine = MockEngine { request ->
            requests += request
            val body = when {
                request.url.encodedPath.endsWith("/users/me") -> """{"data":{"id":"u1","type":"users"}}"""
                request.url.encodedPath.endsWith("/folders") -> folders
                request.url.encodedPath.endsWith("/file-refs") -> fileRefs
                else -> """{"data":[],"links":{"next":null}}"""
            }
            respond(body.replace("\"next\":null", "\"next\":$next"), status, headersOf(HttpHeaders.ContentType, vndApi))
        }
        return JsonApiClient(
            "https://hs.example/jsonapi.php/v1",
            tokenProvider = { "t" },
            httpClient = HttpClient(engine) {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            },
        )
    }

    @Test
    fun `the preview crawl reads two routes and keeps the folder hierarchy`() = runTest {
        val dao = mockk<FileDao>(relaxed = true)
        val folderSlot = slot<List<FolderEntity>>()
        val fileSlot = slot<List<FileRefEntity>>()
        coEvery {
            dao.reconcileCourseTree("c1", "org", capture(folderSlot), capture(fileSlot))
        } returns Unit

        FileRepositoryImpl(dao, client(), FileTreeSyncSession())
            .syncCourseFilesPreview("c1", "org", force = true)

        // Two reads for the whole course, not a pair per folder.
        assertEquals(1, requests.count { it.url.encodedPath.endsWith("/courses/c1/folders") })
        assertEquals(1, requests.count { it.url.encodedPath.endsWith("/courses/c1/file-refs") })
        assertEquals(0, requests.count { it.url.encodedPath.startsWith("/jsonapi.php/v1/folders/") })

        assertEquals(
            listOf("top" to null, "slides" to "top", "week1" to "slides"),
            folderSlot.captured.map { it.id to it.parentFolderId },
            "each folder keeps the parent the server named",
        )
        assertEquals(
            listOf("f-top" to "top", "f-deep" to "week1"),
            fileSlot.captured.map { it.id to it.folderId },
            "a file nested two levels down is cached, one in an unreadable folder is not",
        )
    }

    @Test
    fun `a course without a file area is empty, not failed`() = runTest {
        for (status in listOf(HttpStatusCode.Forbidden, HttpStatusCode.NotFound)) {
            val dao = mockk<FileDao>(relaxed = true)
            val repository = FileRepositoryImpl(dao, client(status), FileTreeSyncSession())

            repository.syncCourseFilesPreview("c1", "org", force = true)
            repository.syncCourseRoot("c1", "org")

            coVerify(exactly = 1) { dao.reconcileCourseTree("c1", "org", emptyList(), emptyList()) }
            coVerify(exactly = 1) { dao.reconcileCourseFolders("c1", "org", emptyList()) }
        }
    }

    @Test
    fun `any other failure is reported and keeps the stored files`() = runTest {
        val dao = mockk<FileDao>(relaxed = true)
        val repository = FileRepositoryImpl(dao, client(HttpStatusCode.InternalServerError), FileTreeSyncSession())

        assertTrue(runCatching { repository.syncCourseFilesPreview("c1", "org", force = true) }.isFailure)

        coVerify(exactly = 0) { dao.reconcileCourseTree(any(), any(), any(), any()) }
    }

    @Test
    fun `a list that breaks off early removes no stored files`() = runTest {
        val dao = mockk<FileDao>(relaxed = true)
        val elsewhere = client(next = "\"https://other.example.org/jsonapi.php/v1/page2\"")
        val repository = FileRepositoryImpl(dao, elsewhere, FileTreeSyncSession())

        assertTrue(runCatching { repository.syncCourseFilesPreview("c1", "org", force = true) }.isFailure)

        coVerify(exactly = 0) { dao.reconcileCourseTree(any(), any(), any(), any()) }
    }

    @Test
    fun `opening a course reads its folders once and keeps their nesting`() = runTest {
        val dao = mockk<FileDao>(relaxed = true)
        val folderSlot = slot<List<FolderEntity>>()
        coEvery { dao.reconcileCourseFolders("c1", "org", capture(folderSlot)) } returns Unit

        FileRepositoryImpl(dao, client(), FileTreeSyncSession()).syncCourseRoot("c1", "org")

        assertEquals(1, requests.size)
        assertEquals(
            listOf(null, "top", "slides"),
            folderSlot.captured.map { it.parentFolderId },
            "only the course's top folder is a root",
        )
    }

    @Test
    fun `opening the personal files keeps their nesting`() = runTest {
        val dao = mockk<FileDao>(relaxed = true)
        val folderSlot = slot<List<FolderEntity>>()
        coEvery { dao.reconcileCourseFolders(PERSONAL_FILES_COURSE_ID, "org", capture(folderSlot)) } returns Unit

        FileRepositoryImpl(dao, client(), FileTreeSyncSession()).syncUserRoot("org")

        assertEquals(listOf(null, "top", "slides"), folderSlot.captured.map { it.parentFolderId })
    }
}
