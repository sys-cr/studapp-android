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
 * Upgrades a database with a queued chat message from before the outbox
 * remembered known comment ids: the message survives with an empty set, and
 * the table for hidden people exists.
 */
@RunWith(AndroidJUnit4::class)
class OutboxKnownIdsMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun upgradingKeepsQueuedMessagesAndAddsHiddenAuthors() {
        helper.createDatabase(DB_NAME, VERSION_BEFORE).use { db ->
            db.execSQL(
                "INSERT INTO blubber_outbox (id, orgId, threadId, authorId, content, createdAt, attempt, stateJson) " +
                    "VALUES ('o1', 'org', 't1', 'u1', 'ok', 100, 0, '{}')",
            )
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, AppDatabase.VERSION, true, *ALL_MIGRATIONS)

        migrated.query("SELECT knownCommentIds FROM blubber_outbox WHERE id = 'o1'").use {
            assertTrue(it.moveToFirst())
            assertEquals("", it.getString(0))
        }
        migrated.query("SELECT COUNT(*) FROM hidden_authors").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        migrated.close()
    }

    private companion object {
        const val DB_NAME = "outbox-known-ids-migration-test.db"
        const val VERSION_BEFORE = 15
    }
}
