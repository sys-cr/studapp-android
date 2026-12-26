// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.files

import android.app.Application
import androidx.compose.runtime.saveable.SaverScope
import de.studapp2.open.core.domain.FileRef
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ViewedFilesTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val folder = File(context.cacheDir, FILES_OPEN_CACHE_DIR)

    private fun fetch(complete: Boolean): File? = runBlocking {
        context.fetchForViewing("a/b") { openSink ->
            openSink("Skript.pdf").use { it.write(1) }
            complete
        }
    }

    @Test
    fun `a file that arrived completely stays, an unfinished one goes`() {
        assertEquals(File(folder, "a_b/Skript.pdf"), fetch(complete = true))
        assertEquals(1L, File(folder, "a_b/Skript.pdf").length())

        assertNull(fetch(complete = false))
        assertEquals(0, folder.walk().count { it.isFile })
    }

    @Test
    fun `the file on screen survives a recreated screen`() {
        val file = FileRef(
            id = "f1",
            name = "Skript.pdf",
            description = null,
            mimeType = "application/pdf",
            size = 3,
            mkdate = 1,
            chdate = 2,
            folderId = "d1",
            courseId = null,
            downloadUrl = null,
            isDownloadable = true,
            isReadable = false,
            orgId = "org",
            ownerId = "u1",
        )
        val scope = SaverScope { true }
        assertEquals(file, with(FileRefSaver) { scope.save(file) }?.let(FileRefSaver::restore))
        assertNull(with(FileRefSaver) { scope.save(null) })
    }
}
