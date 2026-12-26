// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File

@RunWith(RobolectricTestRunner::class)
class InterruptedDownloadsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val notifier = DownloadNotifier(app)
    private val media = Robolectric.buildContentProvider(PendingRows::class.java).create(MediaStore.AUTHORITY).get()

    @Before
    fun grantPermission() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun aDownloadThatEndedWithTheProcessIsReportedAndItsRemainsDeleted() = runBlocking {
        notifier.started("f1", "Skript.pdf")
        notifier.saved("f2", "Folien.pdf", Uri.parse("content://media/external/downloads/9"), "application/pdf")

        clearInterruptedDownloads(app, startedAt = System.currentTimeMillis() + HOUR)

        val texts = shadowOf(manager).allNotifications.associate {
            it.extras.getString(NotificationCompat.EXTRA_TITLE) to it.extras.getString(NotificationCompat.EXTRA_TEXT)
        }
        assertEquals(app.getString(R.string.files_download_notif_failed), texts["Skript.pdf"])
        assertEquals(app.getString(R.string.files_download_notif_saved), texts["Folien.pdf"])
        assertEquals(0, shadowOf(manager).allNotifications.count { it.isOngoing() })
        assertEquals(MediaStore.MATCH_ONLY, media.matchPending)
        assertEquals(listOf("7", "8"), media.deleted)
    }

    @Test
    fun aDownloadOfThisStartKeepsRunning() = runBlocking {
        notifier.started("f1", "Skript.pdf")

        clearInterruptedDownloads(app, startedAt = 0)

        assertEquals(1, shadowOf(manager).allNotifications.count { it.isOngoing() })
    }

    @Test
    fun aCopyForAViewerGoesAfterADay() = runBlocking {
        val folder = File(app.cacheDir, "files_open/f1").apply { mkdirs() }
        val copy = File(folder, "Skript.pdf").apply { writeText("x") }

        clearInterruptedDownloads(app, startedAt = System.currentTimeMillis())
        assertTrue(copy.exists())

        clearInterruptedDownloads(app, startedAt = System.currentTimeMillis() + 25 * HOUR)
        assertFalse(copy.exists())
        assertFalse(folder.exists())
    }

    private fun Notification.isOngoing() = flags and Notification.FLAG_ONGOING_EVENT != 0

    /** A media store with two unfinished downloads of the app. */
    class PendingRows : ContentProvider() {
        val deleted = mutableListOf<String?>()
        var matchPending: Int? = null

        override fun onCreate() = true

        override fun query(uri: Uri, p: Array<String>?, args: Bundle?, signal: CancellationSignal?) =
            MatrixCursor(p).apply {
                matchPending = args?.getInt(MediaStore.QUERY_ARG_MATCH_PENDING)
                addRow(arrayOf(7L))
                addRow(arrayOf(8L))
            }

        override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int {
            deleted += uri.lastPathSegment
            return 1
        }

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun update(uri: Uri, values: ContentValues?, s: String?, a: Array<String>?) = 0
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}
