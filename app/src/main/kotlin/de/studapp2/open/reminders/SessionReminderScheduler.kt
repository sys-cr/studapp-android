// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.reminders

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import de.studapp2.open.core.domain.SessionReminder
import java.util.concurrent.TimeUnit

/**
 * Keeps the pending session reminders in step with a plan. Every reminder is
 * one delayed work item named after its session, so replacing is idempotent
 * and survives a restart of the device; other work of the app stays untouched.
 * Android may run it late on a device lying idle: a punctual one would need the
 * permission for exact alarms.
 */
class SessionReminderScheduler(private val context: Context) {

    /** Makes [reminders] the pending set of session reminders. */
    fun replace(reminders: List<SessionReminder>, nowSeconds: Long = System.currentTimeMillis() / 1000) {
        val work = WorkManager.getInstance(context)
        work.cancelAllWorkByTag(TAG)
        reminders.forEach { reminder ->
            val request = OneTimeWorkRequestBuilder<SessionReminderWorker>()
                .setInitialDelay((reminder.fireAt - nowSeconds).coerceAtLeast(0), TimeUnit.SECONDS)
                // Only the session's id and start: title and room are read from
                // the local store when the reminder fires, so WorkManager's
                // database never holds course data.
                .setInputData(
                    workDataOf(
                        SessionReminderWorker.KEY_EVENT_ID to reminder.eventId,
                        SessionReminderWorker.KEY_START to reminder.start,
                    ),
                )
                .addTag(TAG)
                .build()
            work.enqueueUniqueWork(TAG + reminder.eventId, ExistingWorkPolicy.REPLACE, request)
        }
    }

    /** Withdraws every pending session reminder. */
    fun clear() {
        WorkManager.getInstance(context).cancelAllWorkByTag(TAG)
    }

    private companion object {
        const val TAG = "session-reminder."
    }
}
