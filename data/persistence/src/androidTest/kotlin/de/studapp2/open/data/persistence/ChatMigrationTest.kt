// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Upgrades a database from the version before the chat to the current one and
 * checks that nothing already cached is lost on the way. The chat only adds
 * tables, so an existing install must come through the upgrade with its data
 * intact – a destructive migration would silently empty the app on update.
 */
@RunWith(AndroidJUnit4::class)
class ChatMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun upgradingToTheChatVersionKeepsWhatWasAlreadyCached() {
        helper.createDatabase(DB_NAME, VERSION_BEFORE_CHAT).use { db ->
            db.execSQL(
                "INSERT INTO messages (id, orgId, subject, senderId, senderName, isRead, mkdate) " +
                    "VALUES ('m1', 'org', 'Hallo', 'u1', 'Jemand', 0, 1750000000)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, AppDatabase.VERSION, true, *ALL_MIGRATIONS)

        migrated.query("SELECT subject FROM messages WHERE id = 'm1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Hallo", cursor.getString(0))
        }
        migrated.query("SELECT COUNT(*) FROM blubber_threads").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
    }

    private companion object {
        const val DB_NAME = "chat-migration-test.db"
        const val VERSION_BEFORE_CHAT = 13
    }
}
