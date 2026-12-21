// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.core.repository.ListWindow
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import de.studapp2.open.data.persistence.entity.FileRefEntity
import de.studapp2.open.data.persistence.entity.MessageEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The list queries honour their row limits on a real database. */
@RunWith(AndroidJUnit4::class)
class ListWindowQueryTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun inboxReturnsTheNewestRowsUpToTheLimit() = runBlocking {
        db.messageDao().insertAll((1..7).map { message("m$it", mkdate = it.toLong(), isRead = it % 2 == 0) })

        val window = db.messageDao().getInbox(ORG, 5).first()
        assertEquals(listOf("m7", "m6", "m5", "m4", "m3"), window.map { it.id })
        assertEquals(7, db.messageDao().getInbox(ORG, ListWindow.ALL).first().size)
        assertEquals(listOf("m7", "m5"), db.messageDao().getUnread(ORG, 2).first().map { it.id })
    }

    @Test
    fun announcementQueriesAreBoundedAndCountAll() = runBlocking {
        db.announcementDao().insertAll((1..6).map { announcement("a$it", mkdate = it.toLong()) })
        db.announcementDao().markRead("a6")

        assertEquals(listOf("a6", "a5"), db.announcementDao().getAll(ORG, 2, NOW).first().map { it.id })
        assertEquals(
            listOf("a5", "a4", "a3"),
            db.announcementDao().getUnread(ORG, 3, NOW).first().map { it.id },
        )
        assertEquals(5, db.announcementDao().getUnreadCount(ORG, NOW).first())
        assertEquals("a1", db.announcementDao().getById("a1", ORG).first()?.id)
        assertNull(db.announcementDao().getById("a1", "other-org").first())
    }

    @Test
    fun announcementListsHideItemsPastTheirPublicationEnd() = runBlocking {
        db.announcementDao().insertAll(
            listOf(
                announcement("gone", mkdate = 4, expire = NOW - 1),
                announcement("open", mkdate = 3, expire = NOW + 86_400),
                announcement("endless", mkdate = 2, expire = null),
                announcement("course-gone", mkdate = 1, expire = NOW - 1, courseId = COURSE),
                announcement("course-open", mkdate = 1, expire = null, courseId = COURSE),
            ),
        )

        // "course-open" is an org row too, so it belongs in the org-wide lists.
        assertEquals(
            listOf("open", "endless", "course-open"),
            db.announcementDao().getAll(ORG, ListWindow.ALL, NOW).first().map { it.id },
        )
        assertEquals(
            listOf("open", "endless", "course-open"),
            db.announcementDao().getUnread(ORG, ListWindow.ALL, NOW).first().map { it.id },
        )
        assertEquals(3, db.announcementDao().getUnreadCount(ORG, NOW).first())
        assertEquals(
            listOf("course-open"),
            db.announcementDao().getByCourse(COURSE, ORG, NOW).first().map { it.id },
        )
        // The detail screen keeps its own expiry note, so it must still resolve.
        assertEquals("gone", db.announcementDao().getById("gone", ORG).first()?.id)
    }

    @Test
    fun filePagesCoverEveryRowExactlyOnce() = runBlocking {
        db.fileDao().insertFiles((1..7).map { file("f$it") })

        val seen = mutableListOf<String>()
        var offset = 0
        do {
            val page = db.fileDao().getFilesPage(ORG, 3, offset)
            seen += page.map { it.id }
            offset += page.size
        } while (page.size == 3)
        assertEquals((1..7).map { "f$it" }.sorted(), seen)
    }

    private fun message(id: String, mkdate: Long, isRead: Boolean) = MessageEntity(
        id = id,
        orgId = ORG,
        subject = id,
        senderId = null,
        senderName = null,
        isRead = isRead,
        mkdate = mkdate,
    )

    private fun announcement(id: String, mkdate: Long, expire: Long? = null, courseId: String? = null) =
        AnnouncementEntity(
            id = id,
            title = id,
            content = "",
            mkdate = mkdate,
            expire = expire,
            authorId = null,
            courseId = courseId,
            orgId = ORG,
        )

    private fun file(id: String) = FileRefEntity(
        id = id,
        orgId = ORG,
        folderId = "folder",
        courseId = null,
        name = id,
        description = null,
        mimeType = null,
        size = 0L,
        isDownloadable = true,
        downloadUrl = null,
        mkdate = 0L,
        chdate = 0L,
    )

    private companion object {
        const val ORG = "org"
        const val COURSE = "course-1"

        /** Fixed cut-off so the assertions do not depend on the wall clock. */
        const val NOW = 1_700_000_000L
    }
}
