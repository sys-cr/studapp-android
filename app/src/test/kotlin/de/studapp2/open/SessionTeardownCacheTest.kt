// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.feature.files.FILES_OPEN_CACHE_DIR
import de.studapp2.open.feature.files.SCAN_CACHE_DIR
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The teardown deletes cache directories by name, so a directory the app writes
 * personal content to is only cleared if somebody remembered to list it. One of
 * them was not: files copied out for an external viewer survived both sign-out
 * and the erase-all-local-data action.
 */
class SessionTeardownCacheTest {
    @Test
    fun `the directory opened files are copied to is cleared on teardown`() {
        assertTrue(
            "Files handed to an external viewer would survive sign-out",
            FILES_OPEN_CACHE_DIR in SessionTeardown.CACHE_DIRS,
        )
    }

    @Test
    fun `photographed scan pages are cleared on teardown`() {
        assertTrue(
            "Photos of a scanned document would survive sign-out",
            SCAN_CACHE_DIR in SessionTeardown.CACHE_DIRS,
        )
    }
}
