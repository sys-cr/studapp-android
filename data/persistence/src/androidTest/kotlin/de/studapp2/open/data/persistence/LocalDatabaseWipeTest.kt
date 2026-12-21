// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import de.studapp2.open.data.persistence.entity.CourseEntity
import de.studapp2.open.data.persistence.entity.SyncStampEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Proves the wipe against a real Room database. A mocked database can only show
 * that a clear was requested; it cannot show that the rows are gone, which is
 * exactly how a main-thread clear once passed its tests while wiping nothing.
 */
@RunWith(AndroidJUnit4::class)
class LocalDatabaseWipeTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun wipeCalledFromTheMainThreadRemovesEveryRow() = runBlocking {
        db.courseDao().insertAll(listOf(course("a"), course("b")))
        db.syncStampDao().upsert(SyncStampEntity("org", "news", 1L, 1L, deltaRejected = false))
        assertEquals(2, count("courses"))
        assertEquals(1, count("sync_stamps"))

        // Run the wipe the way a view model does: from the main thread.
        withContext(Dispatchers.Main) {
            check(Looper.myLooper() == Looper.getMainLooper())
            db.clearAllTablesOffMain()
        }

        assertEquals(0, count("courses"))
        // Delta-sync stamps go too, so the next sign-in starts with a full fetch.
        assertEquals(0, count("sync_stamps"))
    }

    @Test
    fun plainClearOnTheMainThreadIsRejectedByRoom() {
        // Documents why the off-main helper exists: Room refuses this call.
        val error = runBlocking(Dispatchers.Main) { runCatching { db.clearAllTables() }.exceptionOrNull() }
        assertEquals(IllegalStateException::class.java, error?.javaClass)
    }

    private suspend fun count(table: String): Int = withContext(Dispatchers.IO) {
        db.query("SELECT COUNT(*) FROM $table", null).use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }
    }

    private fun course(id: String) = CourseEntity(
        id = id, number = null, title = "Course $id", subtitle = null, description = null,
        courseType = null, location = null, semesterId = null, orgId = "org", colorGroup = null,
    )
}
