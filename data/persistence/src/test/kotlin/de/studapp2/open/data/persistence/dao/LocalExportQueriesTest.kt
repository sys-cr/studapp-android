// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.dao

import androidx.room.Room
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.entity.FileRefEntity
import de.studapp2.open.data.persistence.entity.FolderEntity
import de.studapp2.open.data.persistence.entity.MessageEntity
import de.studapp2.open.data.persistence.entity.ScheduleSlotEntity
import de.studapp2.open.data.persistence.repository.BlubberOutboxRepositoryImpl
import de.studapp2.open.data.persistence.repository.HiddenAuthorRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The stores added for the data export, "hide this person" and the outbox's
 * duplicate check, against a real (Robolectric) SQLite: each keeps to its
 * organisation and survives the round trip through its columns.
 */
@RunWith(RobolectricTestRunner::class)
class LocalExportQueriesTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun hiddenPeopleAreKeptPerOrganisationAndCanBeShownAgain() = runBlocking {
        val repository = HiddenAuthorRepositoryImpl(db.hiddenAuthorDao())
        repository.hide(HiddenAuthor(ORG, "u1", "Erste Person", hiddenAt = 1))
        repository.hide(HiddenAuthor(ORG, "u2", "Zweite Person", hiddenAt = 2))
        repository.hide(HiddenAuthor(OTHER_ORG, "u1", "Andere Hochschule", hiddenAt = 3))

        assertEquals(listOf("u2", "u1"), repository.all(ORG).map { it.authorId })
        repository.unhide("u2", ORG)

        assertEquals(listOf("u1"), repository.observe(ORG).first().map { it.authorId })
        assertEquals(listOf("Andere Hochschule"), repository.all(OTHER_ORG).map { it.name })
    }

    @Test
    fun unreadMessagesOfHiddenPeopleNeitherShowNorCount() = runBlocking {
        db.messageDao().insertAll(
            listOf(
                message("m1", sender = "u1", mkdate = 1),
                message("m2", sender = "u-hidden", mkdate = 2),
                message("m3", sender = null, mkdate = 3),
            ),
        )
        assertEquals(3, db.messageDao().getUnreadCount(ORG).first())

        HiddenAuthorRepositoryImpl(db.hiddenAuthorDao()).hide(HiddenAuthor(ORG, "u-hidden", "Person", hiddenAt = 1))

        assertEquals(listOf("m3", "m1"), db.messageDao().getUnread(ORG, limit = 10).first().map { it.id })
        assertEquals(2, db.messageDao().getUnreadCount(ORG).first())
        // Hiding someone at another institution changes nothing here.
        HiddenAuthorRepositoryImpl(db.hiddenAuthorDao()).hide(HiddenAuthor(OTHER_ORG, "u1", "Andere", hiddenAt = 2))
        assertEquals(2, db.messageDao().getUnreadCount(ORG).first())
    }

    @Test
    fun theOutboxRemembersTheCommentsKnownWhenQueueing() = runBlocking {
        val repository = BlubberOutboxRepositoryImpl(db.blubberOutboxDao())
        val item = BlubberOutboxItem(
            id = "o1",
            orgId = ORG,
            threadId = "t1",
            authorId = "me",
            content = "ok",
            createdAt = 10,
            state = BlubberOutboxState.Pending(10),
            knownCommentIds = setOf("c1", "c2"),
        )

        repository.save(item)
        repository.save(item.copy(id = "o2", knownCommentIds = emptySet()))

        assertEquals(setOf("c1", "c2"), repository.all(ORG).single { it.id == "o1" }.knownCommentIds)
        assertEquals(emptySet<String>(), repository.all(ORG).single { it.id == "o2" }.knownCommentIds)
    }

    @Test
    fun theExportQueriesReturnEveryStoredRowOfTheOrganisation() = runBlocking {
        db.fileDao().insertFolders(listOf(folder("f1", ORG), folder("f2", OTHER_ORG)))
        db.fileDao().insertFiles(listOf(file("d1", ORG), file("d2", OTHER_ORG)))
        db.scheduleDao().insertAll(listOf(slot("s1", ORG, "ws"), slot("s2", ORG, "ss"), slot("s3", OTHER_ORG, "ws")))

        assertEquals(listOf("f1"), db.fileDao().getAllFolders(ORG).map { it.id })
        assertEquals(listOf("d1"), db.fileDao().getAllFiles(ORG).map { it.id })
        assertEquals(setOf("s1", "s2"), db.scheduleDao().getAllSlots(ORG).map { it.id }.toSet())
    }

    private fun message(id: String, sender: String?, mkdate: Long) = MessageEntity(
        id = id,
        orgId = ORG,
        subject = id,
        senderId = sender,
        senderName = sender,
        isRead = false,
        mkdate = mkdate,
    )

    private fun folder(id: String, org: String) = FolderEntity(
        id = id,
        orgId = org,
        parentFolderId = null,
        courseId = "c1",
        name = id,
        description = null,
        mkdate = 0,
        chdate = 0,
    )

    private fun file(id: String, org: String) = FileRefEntity(
        id = id,
        orgId = org,
        folderId = "f1",
        courseId = "c1",
        name = id,
        description = null,
        mimeType = null,
        size = 1,
        isDownloadable = true,
        downloadUrl = null,
        mkdate = 0,
        chdate = 0,
    )

    private fun slot(id: String, org: String, semester: String) = ScheduleSlotEntity(
        id = id,
        orgId = org,
        semesterId = semester,
        title = id,
        weekday = 1,
        startMinutes = 600,
        endMinutes = 690,
        location = null,
    )

    private companion object {
        const val ORG = "org"
        const val OTHER_ORG = "other"
    }
}
