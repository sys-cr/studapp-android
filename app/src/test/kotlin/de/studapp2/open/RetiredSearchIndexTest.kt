// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** The search index of earlier versions is deleted on upgrade, and nothing else in `files/`. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class RetiredSearchIndexTest {

    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `the index directory of an earlier version is deleted`() {
        val index = File(context.filesDir, "appsearch/icing/document_dir/document_log")
            .apply { parentFile?.mkdirs() }
            .apply { writeText("Klausur verlegt") }
        val unrelated = File(context.filesDir, "tessdata/deu.traineddata").apply {
            parentFile?.mkdirs()
            writeText("kept")
        }

        assertTrue(RetiredSearchIndex.delete(context))

        assertFalse(index.exists())
        assertFalse(File(context.filesDir, "appsearch").exists())
        assertTrue("only the index goes", unrelated.exists())
    }

    @Test
    fun `without an index there is nothing to do`() {
        assertTrue(RetiredSearchIndex.delete(context))
        assertTrue(RetiredSearchIndex.delete(context))
    }
}
