// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.Room
import de.studapp2.open.data.persistence.entity.AnnouncementEntity
import de.studapp2.open.data.persistence.entity.FileOpenEntity
import de.studapp2.open.data.persistence.entity.FileRefEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The data export reads what is stored, not what the lists show. */
@RunWith(RobolectricTestRunner::class)
class ExportQueriesTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @After
    fun tearDown() = db.close()

    @Test
    fun anExpiredAnnouncementIsStoredThoughNoListShowsIt() = runBlocking {
        db.announcementDao().insertAll(listOf(announcement("a1", expire = 10), announcement("a2", expire = null)))

        assertEquals(listOf("a2"), db.announcementDao().getAll("org", -1, nowSeconds = 20).first().map { it.id })
        assertEquals(setOf("a1", "a2"), db.announcementDao().getAllStored("org").map { it.id }.toSet())
    }

    @Test
    fun anOpenedFileStaysInTheTrailAfterItsEntryIsGone() = runBlocking {
        db.fileDao().insertFiles(listOf(file("f1")))
        db.fileDao().recordOpen(FileOpenEntity("f1", "org", openedAt = 2))
        db.fileDao().recordOpen(FileOpenEntity("gone", "org", openedAt = 1))
        db.fileDao().recordOpen(FileOpenEntity("other", "org2", openedAt = 3))

        val trail = db.fileDao().getOpenedFileTrail("org")

        assertEquals(listOf("f1" to "f1.pdf", "gone" to ""), trail.map { it.fileId to it.name })
    }

    private fun announcement(id: String, expire: Long?) = AnnouncementEntity(
        id = id,
        title = "Raumänderung",
        content = "",
        mkdate = 1,
        expire = expire,
        authorId = null,
        courseId = "c1",
        orgId = "org",
    )

    private fun file(id: String) = FileRefEntity(
        id = id,
        orgId = "org",
        folderId = "d1",
        courseId = "c1",
        name = "$id.pdf",
        description = null,
        mimeType = "application/pdf",
        size = 1,
        isDownloadable = true,
        downloadUrl = null,
        mkdate = 1,
        chdate = 1,
    )
}
