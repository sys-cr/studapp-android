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

/** Upgrading keeps the stored rows and adds the empty site table. */
@RunWith(AndroidJUnit4::class)
class OrganizationMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun upgradingAddsTheSiteTable() {
        helper.createDatabase(DB_NAME, VERSION_BEFORE).use { db ->
            db.execSQL(
                "INSERT INTO hidden_authors (orgId, authorId, name, hiddenAt) VALUES ('org', 'a1', 'A', 1)",
            )
        }

        val migrated = helper.runMigrationsAndValidate(DB_NAME, AppDatabase.VERSION, true, *ALL_MIGRATIONS)

        migrated.query("SELECT COUNT(*) FROM hidden_authors").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
        migrated.execSQL(
            "INSERT INTO organization (id, snapshot, etag, fetchedAt) VALUES ('studip.example.org', '{}', NULL, 1)",
        )
        migrated.query("SELECT id FROM organization").use {
            assertTrue(it.moveToFirst())
            assertEquals("studip.example.org", it.getString(0))
        }
        migrated.close()
    }

    private companion object {
        const val DB_NAME = "organization-migration-test.db"
        const val VERSION_BEFORE = 16
    }
}
