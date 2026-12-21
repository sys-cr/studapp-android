// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import de.studapp2.open.MainActivity
import de.studapp2.open.R
import de.studapp2.open.core.domain.Event
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.flow.first
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf

/**
 * Posts one session reminder: the session title, when it starts and the room –
 * nothing else. The work carries only the session's id and start; title and
 * room come from the local store when the reminder fires, so a session that
 * is gone, cancelled or moved in the meantime – or the data of a signed-out
 * account – stays silent. A locked screen shows only that a session starts
 * soon, like the other notifications of the app. A reminder that comes too
 * late, after the session began, stays silent too.
 */
class SessionReminderWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params),
    KoinComponent {

    private val sessionRepository: SessionStateRepository by inject()

    override suspend fun doWork(): Result {
        val start = inputData.getLong(KEY_START, 0)
        val now = System.currentTimeMillis()
        val manager = NotificationManagerCompat.from(applicationContext)
        if (start * MILLIS <= now || !manager.areNotificationsEnabled()) return Result.success()
        val event = suspendCatching { storedSession(inputData.getString(KEY_EVENT_ID), start) }.getOrNull()
        if (event == null || event.isCancelled) return Result.success()
        ensureChannel()
        val relative = DateUtils.getRelativeTimeSpanString(start * MILLIS, now, DateUtils.MINUTE_IN_MILLIS)
        val starts = applicationContext.getString(R.string.reminder_body, relative)
        val room = event.location?.trim()?.takeIf { it.isNotEmpty() }
        val body = room?.let { "$starts · $it" } ?: starts
        val tap = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Title and room are course data: a locked screen shows only that a
        // session starts soon.
        val publicVersion = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(applicationContext.getString(R.string.reminder_public_title))
            .setContentText(starts)
            .build()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(event.displayTitle.orEmpty())
            .setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(event.id.hashCode(), notification)
        } catch (ignored: SecurityException) {
            // The permission was withdrawn after planning – nothing to show.
        }
        return Result.success()
    }

    /** The stored session [eventId] of the signed-in account, when it still starts at [start]. */
    private suspend fun storedSession(eventId: String?, start: Long): Event? {
        eventId ?: return null
        val session = sessionRepository.currentSession() ?: return null
        val events: EventRepository = getKoin().get { parametersOf(session.jsonApiBaseUrl, session.orgId) }
        return events.getEventsInRange(start, start, session.orgId).first()
            .firstOrNull { it.id == eventId && it.start == start }
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = applicationContext.getString(R.string.reminder_channel_desc) },
        )
    }

    internal companion object {
        const val KEY_EVENT_ID = "event_id"
        const val KEY_START = "start"
        const val CHANNEL_ID = "studapp_reminders"
        private const val MILLIS = 1000L
    }
}
