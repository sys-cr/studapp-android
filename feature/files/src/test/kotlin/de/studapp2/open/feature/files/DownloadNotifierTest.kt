// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DownloadNotifierTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(NotificationManager::class.java)
    private val notifier = DownloadNotifier(app)

    @Before
    fun grantPermission() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun started_postsOngoingProgressWithFileName() {
        notifier.started("f1", "Skript.pdf")

        val n = only()
        assertEquals("Skript.pdf", n.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(n.extras.getBoolean(NotificationCompat.EXTRA_PROGRESS_INDETERMINATE))
    }

    @Test
    fun saved_replacesProgressWithTappableResult() {
        notifier.started("f1", "Skript.pdf")
        notifier.saved("f1", "Skript.pdf", Uri.parse("content://media/external/downloads/7"), "application/pdf")

        val n = only()
        assertEquals(0, n.flags and Notification.FLAG_ONGOING_EVENT)
        assertTrue(n.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertNotNull(n.contentIntent)
        assertEquals(
            app.getString(R.string.files_download_notif_saved),
            n.extras.getString(NotificationCompat.EXTRA_TEXT),
        )
    }

    @Test
    fun failed_replacesProgressWithError() {
        notifier.started("f1", "Skript.pdf")
        notifier.failed("f1", "Skript.pdf")

        val n = only()
        assertEquals(0, n.flags and Notification.FLAG_ONGOING_EVENT)
        assertEquals(
            app.getString(R.string.files_download_notif_failed),
            n.extras.getString(NotificationCompat.EXTRA_TEXT),
        )
    }

    @Test
    fun everyEntry_hidesFileNameOnLockScreen() {
        notifier.started("f1", "Kündigung Müller.pdf")
        val uri = Uri.parse("content://media/external/downloads/7")
        notifier.saved("f2", "Kündigung Müller.pdf", uri, "application/pdf")
        notifier.failed("f3", "Kündigung Müller.pdf")

        val all = shadowOf(manager).allNotifications
        assertEquals(3, all.size)
        all.forEach { n ->
            assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility)
            val public = checkNotNull(n.publicVersion) { "no public version" }
            assertEquals(
                app.getString(R.string.files_download_notif_public_title),
                public.extras.getString(NotificationCompat.EXTRA_TITLE),
            )
            val shown = listOf(NotificationCompat.EXTRA_TITLE, NotificationCompat.EXTRA_TEXT)
                .map { public.extras.getCharSequence(it).toString() }
            assertTrue(shown.none { "Müller" in it })
        }
    }

    @Test
    fun cancel_removesProgress() {
        notifier.started("f1", "Skript.pdf")
        notifier.cancel("f1")

        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun withoutPermission_postsNothing() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifier.started("f1", "Skript.pdf")

        assertNull(shadowOf(manager).allNotifications.firstOrNull())
    }

    private fun only(): Notification {
        val all = shadowOf(manager).allNotifications
        assertEquals(1, all.size)
        return all.single()
    }
}
