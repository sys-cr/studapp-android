// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.storage

import de.studapp2.open.data.persistence.AppDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Fails when production code starts keeping data somewhere [StorageInventory]
 * does not list – which is how personal data would survive sign-out: a new
 * cache directory nobody added to the teardown.
 */
class StorageInventoryGuardTest {

    @Test
    fun `every storage location in production code is inventoried`() {
        val unlisted = ProductionSources.storageDeclarations() - StorageInventory.declarations.toSet()

        assertEquals(
            "New storage location(s) – add each to StorageInventory, make SessionTeardown clear it " +
                "(or mark it KEPT with a reason) and seed it in SessionTeardownStorageTest",
            emptyList<Declaration>(),
            unlisted.distinct(),
        )
    }

    @Test
    fun `the inventory lists no location the code no longer has`() {
        // Counted per line, so a second cache directory in an already listed file
        // shows up as a surplus line instead of hiding behind the first.
        val found = ProductionSources.storageDeclarations().groupingBy { it }.eachCount()
        val listed = StorageInventory.declarations.groupingBy { it }.eachCount()

        assertEquals("inventory and code disagree on how many lines use each API", listed, found)
    }

    @Test
    fun `the canteen cache tables exist and are inventoried as wiped`() {
        val schema = File(
            ProductionSources.root,
            "data/persistence/schemas/de.studapp2.open.data.persistence.AppDatabase/${AppDatabase.VERSION}.json",
        ).readText()

        listOf("mensa_days", "mensa_canteens").forEach { table ->
            assertTrue("$table missing from the schema", "\"tableName\": \"$table\"" in schema)
            assertTrue(
                "$table not inventoried as wiped",
                StorageInventory.locations.any { table in it.name && it.retention == Retention.WIPED },
            )
        }
    }

    @Test
    fun `the scan finds what it is meant to find`() {
        // A guard that finds nothing proves nothing: the scan has to see the
        // locations everybody knows about.
        val apis = ProductionSources.storageDeclarations().map { it.api }.toSet()

        assertTrue(apis.containsAll(listOf(StorageApi.ROOM, StorageApi.DATASTORE, StorageApi.CACHE_DIR)))
    }
}
