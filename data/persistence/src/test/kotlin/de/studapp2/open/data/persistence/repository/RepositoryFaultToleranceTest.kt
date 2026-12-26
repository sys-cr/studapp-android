// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.AnnouncementEditResult
import de.studapp2.open.core.domain.LecturerSendResult
import de.studapp2.open.core.domain.MessageSendResult
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.UploadDocument
import de.studapp2.open.core.repository.FileTreeSyncSession
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.dao.AnnouncementDao
import de.studapp2.open.data.persistence.dao.CourseDao
import de.studapp2.open.data.persistence.dao.EventDao
import de.studapp2.open.data.persistence.dao.FileDao
import de.studapp2.open.data.persistence.dao.MessageDao
import de.studapp2.open.data.persistence.dao.ScheduleDao
import de.studapp2.open.data.persistence.sync.DeltaSyncRunner
import de.studapp2.open.data.persistence.sync.SyncResource
import de.studapp2.open.data.persistence.sync.SyncStamp
import de.studapp2.open.data.persistence.sync.SyncStampStore
import de.studapp2.open.data.testing.FaultyServer
import de.studapp2.open.data.testing.RecordingFake
import de.studapp2.open.data.testing.TransportFault
import de.studapp2.open.data.testing.assertCancellationPropagates
import de.studapp2.open.data.testing.assertSurvives
import de.studapp2.open.data.testing.recordingFake
import de.studapp2.open.data.testing.thrownUnder
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.io.ByteArrayInputStream
import java.io.IOException

/**
 * The repositories that talk to Stud.IP, against every [TransportFault].
 *
 * Invariants: a method that promises a result never throws; a sync may throw
 * (every caller wraps it in `suspendCatching`) but must not have touched the
 * cache on the way – no delete, no reconcile, no replace, no rows from an
 * answer that never came – and must not advance the delta-sync stamp, or the
 * next run would skip what this one missed.
 *
 * The DAOs are [RecordingFake]s, so a destructive DAO method added later is
 * checked without anyone having to list it here.
 */
class RepositoryFaultToleranceTest {

    private class MemoryStampStore : SyncStampStore {
        val stamps = mutableMapOf<Pair<String, SyncResource>, SyncStamp>()

        override suspend fun read(orgId: String, resource: SyncResource): SyncStamp? = stamps[orgId to resource]

        override suspend fun write(orgId: String, resource: SyncResource, stamp: SyncStamp) {
            stamps[orgId to resource] = stamp
        }
    }

    private val stamps = MemoryStampStore()
    private val deltaSync = DeltaSyncRunner(stamps)

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `messages keep the cached mailbox`(fault: TransportFault) = runTest {
        val dao = recordingFake<MessageDao>()
        val server = FaultyServer(fault)
        val repo = MessageRepositoryImpl(dao.instance, server.client(), deltaSync)

        thrownUnder(fault) { repo.syncMessages(ORG) }
        assertNull(assertSurvives(fault) { repo.fetchMessageBody("m1") })
        assertTrue(assertSurvives(fault) { repo.sendCourseMassMail("c1", "S", "B") } is LecturerSendResult.Failed)
        val sent = assertSurvives(fault) { repo.sendMessage(listOf("u2"), "S", "B") }
        assertEquals(fault.acceptedByServer, sent == MessageSendResult.Sent, "$sent")

        assertTrue(server.faulted > 0)
        assertCacheUntouched(fault, dao)
        assertTrue(stamps.stamps.isEmpty(), "a failed run advanced the stamp: ${stamps.stamps}")
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `marking read locally survives a failed request`(fault: TransportFault) = runTest {
        val dao = recordingFake<MessageDao>().apply { stub("getUnreadIds") { listOf("m1", "m2") } }
        val repo = MessageRepositoryImpl(dao.instance, FaultyServer(fault).client(), deltaSync)

        assertSurvives(fault) { repo.markRead("m1", ORG) }
        assertSurvives(fault) { repo.markAllRead(ORG) }
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `courses keep the cached semester`(fault: TransportFault) = runTest {
        val dao = recordingFake<CourseDao>()
        val repo = CourseRepositoryImpl(dao.instance, FaultyServer(fault).client())

        thrownUnder(fault) { repo.syncCoursesForSemester("s1", ORG) }
        thrownUnder(fault) { repo.syncCoursesForSemester("", ORG) }
        assertTrue(assertSurvives(fault) { repo.teachingCourseIds(ORG) }.isEmpty())
        assertTrue(assertSurvives(fault) { repo.courseLecturers("c1") }.isEmpty())
        assertNull(assertSurvives(fault) { repo.courseLecturerNames("c1") })
        assertTrue(assertSurvives(fault) { repo.courseMembers("c1") }.isEmpty())

        assertCacheUntouched(fault, dao)
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `events keep the cached calendar`(fault: TransportFault) = runTest {
        val dao = recordingFake<EventDao>()
        val repo = EventRepositoryImpl(dao.instance, FaultyServer(fault).client(), deltaSync, EnrolledCourseIdsCache())

        assertNotNull(thrownUnder(fault) { repo.syncEvents(ORG) }, "a failed run looked complete")
        assertSurvives(fault) { repo.syncCourseEvents("c1", ORG) }

        assertCacheUntouched(fault, dao)
        assertTrue(stamps.stamps.isEmpty(), "a failed run advanced the stamp: ${stamps.stamps}")
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `announcements keep the cached news`(fault: TransportFault) = runTest {
        val dao = recordingFake<AnnouncementDao>()
        val repo = AnnouncementRepositoryImpl(
            dao.instance,
            FaultyServer(fault).client(),
            deltaSync,
            EnrolledCourseIdsCache(),
        )

        assertSurvives(fault) { repo.syncAnnouncements(ORG) }
        thrownUnder(fault) { repo.syncCourseAnnouncements("c1", ORG) }
        val created = assertSurvives(fault) { repo.createCourseAnnouncement("c1", "T", "C", null) }
        assertEquals(fault.acceptedByServer, created is LecturerSendResult.Sent, "$created")
        // The edit reads the announcement first; without a usable answer it never writes.
        val edited = assertSurvives(fault) { repo.updateAnnouncement("n1", ORG, "T", "C", null) }
        assertTrue(edited is AnnouncementEditResult.Failed, "$edited")

        assertCacheUntouched(fault, dao)
        assertTrue(stamps.stamps.isEmpty(), "a failed run advanced the stamp: ${stamps.stamps}")
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `a delete without confirmation keeps the cached announcement`(fault: TransportFault) = runTest {
        val dao = recordingFake<AnnouncementDao>()
        val repo = AnnouncementRepositoryImpl(dao.instance, FaultyServer(fault).client(), deltaSync)

        val deleted = assertSurvives(fault) { repo.deleteAnnouncement("n1", ORG) }

        // Only Stud.IP's own 2xx counts as deleted; then the row goes, as it should.
        assertEquals(fault.acceptedByServer, deleted == AnnouncementEditResult.Done, "$deleted")
        if (!fault.acceptedByServer) assertCacheUntouched(fault, dao)
    }

    @ParameterizedTest
    @EnumSource(TransportFault::class)
    fun `files keep the cached tree`(fault: TransportFault) = runTest {
        val dao = recordingFake<FileDao>()
        val session = FileTreeSyncSession()
        val repo = FileRepositoryImpl(dao.instance, FaultyServer(fault).client(), session)

        thrownUnder(fault) { repo.syncCourseRoot("c1", ORG) }
        thrownUnder(fault) { repo.syncUserRoot(ORG) }
        thrownUnder(fault) { repo.syncFolder("f1", "c1", ORG) }
        assertNotNull(thrownUnder(fault) { repo.syncCourseFilesPreview("c1", ORG) }, "a failed crawl looked complete")
        val uploaded = assertSurvives(fault) { repo.uploadFile("f1", "c1", document(), ORG) }

        assertEquals(fault.acceptedByServer, uploaded)
        assertCacheUntouched(fault, dao)
        // A failed crawl gives its claim back, so the next visit tries again.
        assertTrue(session.claim(session.key(ORG, "c1"), force = false), "the failed crawl kept its claim")
    }

    @Test
    fun `a cancelled file crawl gives its claim back`() = runTest {
        val session = FileTreeSyncSession()
        assertCancellationPropagates { client ->
            FileRepositoryImpl(recordingFake<FileDao>().instance, client, session)
                .syncCourseFilesPreview("c1", ORG, force = false)
        }
        assertTrue(session.claim(session.key(ORG, "c1"), force = false), "the cancelled crawl kept its claim")
    }

    @Test
    fun `an unresolved user is a failure, not an empty answer`() = runTest {
        val client = mockk<JsonApiClient> { coEvery { currentUserId() } returns null }
        val semester = Semester("s1", "s1", "s1", 0, 1, isCurrent = true, visible = true, orgId = ORG)

        assertThrows<IOException> {
            FileRepositoryImpl(recordingFake<FileDao>().instance, client, FileTreeSyncSession()).syncUserRoot(ORG)
        }
        assertThrows<IOException> {
            ScheduleRepositoryImpl(recordingFake<ScheduleDao>().instance, client).syncSchedule(ORG, semester)
        }
        assertThrows<IOException> {
            EventRepositoryImpl(recordingFake<EventDao>().instance, client, deltaSync).syncEvents(ORG)
        }
        assertThrows<IOException> {
            CourseRepositoryImpl(recordingFake<CourseDao>().instance, client).syncCoursesForSemester("s1", ORG)
        }
    }

    @Test
    fun `a cancelled sync is not swallowed`() = runTest {
        assertCancellationPropagates { client ->
            MessageRepositoryImpl(recordingFake<MessageDao>().instance, client, deltaSync).syncMessages(ORG)
        }
        assertCancellationPropagates { client ->
            EventRepositoryImpl(recordingFake<EventDao>().instance, client, deltaSync).syncEvents(ORG)
        }
        assertCancellationPropagates { client ->
            AnnouncementRepositoryImpl(recordingFake<AnnouncementDao>().instance, client, deltaSync)
                .syncAnnouncements(ORG)
        }
        assertCancellationPropagates { client ->
            CourseRepositoryImpl(recordingFake<CourseDao>().instance, client).syncCoursesForSemester("s1", ORG)
        }
        assertCancellationPropagates { client ->
            FileRepositoryImpl(recordingFake<FileDao>().instance, client, FileTreeSyncSession())
                .syncCourseFilesPreview("c1", ORG)
        }
    }

    @Test
    fun `a cancelled send is not reported as failed`() = runTest {
        assertCancellationPropagates { client ->
            MessageRepositoryImpl(recordingFake<MessageDao>().instance, client).sendCourseMassMail("c1", "S", "B")
        }
        assertCancellationPropagates { client ->
            AnnouncementRepositoryImpl(recordingFake<AnnouncementDao>().instance, client, deltaSync)
                .createCourseAnnouncement("c1", "T", "C", null)
        }
        assertCancellationPropagates { client ->
            AnnouncementRepositoryImpl(recordingFake<AnnouncementDao>().instance, client, deltaSync)
                .updateAnnouncement("n1", ORG, "T", "C", null)
        }
        assertCancellationPropagates { client ->
            AnnouncementRepositoryImpl(recordingFake<AnnouncementDao>().instance, client, deltaSync)
                .deleteAnnouncement("n1", ORG)
        }
    }

    /** No destructive call, and no rows written from an answer that never came. */
    private fun assertCacheUntouched(fault: TransportFault, dao: RecordingFake<*>) {
        val destructive = dao.recorded.filter { call -> DESTRUCTIVE.any { call.name.startsWith(it) } }
        assertEquals(emptyList<RecordingFake.Call>(), destructive, "cache wiped under $fault")
        val written = dao.recorded.filter { call ->
            WRITES.any { call.name.startsWith(it) } && call.args.any { it is Collection<*> && it.isNotEmpty() }
        }
        assertEquals(emptyList<RecordingFake.Call>(), written, "rows written under $fault")
    }

    private fun document() = object : UploadDocument {
        override fun describe() = UploadDocument.Description("a.pdf", "application/pdf", 3)

        override fun open() = ByteArrayInputStream(byteArrayOf(1, 2, 3))
    }

    private companion object {
        const val ORG = "org"
        val DESTRUCTIVE = listOf("delete", "reconcile", "replace")
        val WRITES = listOf("insert", "upsert")
    }
}
