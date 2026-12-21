// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Creates the current version from its exported schema and opens it with Room,
 * which fails on an identity-hash mismatch. Catches entity changes that were
 * made without bumping the version or re-exporting the schema.
 */
@RunWith(AndroidJUnit4::class)
class SchemaTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun currentVersionIsCreatedFromTheExportedSchema() {
        helper.createDatabase(DB_NAME, AppDatabase.VERSION).close()

        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, DB_NAME)
            .build()
        try {
            db.openHelper.writableDatabase
        } finally {
            db.close()
        }
    }

    private companion object {
        const val DB_NAME = "schema-test.db"
    }
}
