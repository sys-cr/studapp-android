// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * System notification for a file saved to Downloads: an ongoing progress entry
 * while it loads, replaced by a tappable "saved" entry or an error. One entry
 * per file. Without the notification permission nothing is posted and the
 * in-app snackbar remains the only feedback.
 */
internal class DownloadNotifier(private val context: Context) {

    /** Shows the ongoing progress entry for [name]. */
    fun started(fileId: String, name: String) {
        post(notificationId(fileId), android.R.drawable.stat_sys_download, R.string.files_download_notif_loading) {
            setContentTitle(name)
                .setProgress(0, 0, true)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
        }
    }

    /** Replaces the progress entry with one that opens the saved file at [uri]. */
    fun saved(fileId: String, name: String, uri: Uri, mimeType: String) {
        val open = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val tap = PendingIntent.getActivity(
            context,
            notificationId(fileId),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        post(notificationId(fileId), android.R.drawable.stat_sys_download_done, R.string.files_download_notif_saved) {
            setContentTitle(name)
                .setContentIntent(tap)
                .setAutoCancel(true)
        }
    }

    /** Replaces the progress entry with an error for [name]. */
    fun failed(fileId: String, name: String) = failed(notificationId(fileId), name)

    /** Turns the progress entries posted before [startedAt] into errors: their downloads ended with the process. */
    fun failInterrupted(startedAt: Long) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.activeNotifications
            .filter { it.notification.channelId == CHANNEL_ID && it.isOngoing && it.postTime < startedAt }
            .forEach { failed(it.id, it.notification.extras.getString(NotificationCompat.EXTRA_TITLE).orEmpty()) }
    }

    private fun failed(id: Int, name: String) {
        post(id, android.R.drawable.stat_notify_error, R.string.files_download_notif_failed) {
            setContentTitle(name)
                .setAutoCancel(true)
        }
    }

    /** Removes the entry, e.g. when the download was cancelled. */
    fun cancel(fileId: String) {
        NotificationManagerCompat.from(context).cancel(notificationId(fileId))
    }

    /**
     * Posts one entry. The file name is course content, so the entry is private:
     * a locked screen shows [publicVersion] with the status and a generic title
     * instead of the name.
     */
    private fun post(
        id: Int,
        @DrawableRes icon: Int,
        @StringRes status: Int,
        configure: NotificationCompat.Builder.() -> NotificationCompat.Builder,
    ) {
        val manager = NotificationManagerCompat.from(context)
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted || !manager.areNotificationsEnabled()) return
        ensureChannel()
        val statusText = context.getString(status)
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(context.getString(R.string.files_download_notif_public_title))
            .setContentText(statusText)
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentText(statusText)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .configure()
            .build()
        try {
            manager.notify(id, notification)
        } catch (ignored: SecurityException) {
            // POST_NOTIFICATIONS not granted at runtime → snackbar only.
        }
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.files_download_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = context.getString(R.string.files_download_channel_desc) },
            )
        }
    }

    private fun notificationId(fileId: String) = ID_BASE + (fileId.hashCode() and ID_MASK)

    private companion object {
        const val CHANNEL_ID = "studapp_downloads"
        const val ID_BASE = 0x5000_0000
        const val ID_MASK = 0x0FFF_FFFF
    }
}
