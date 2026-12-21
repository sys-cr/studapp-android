// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Schedules the periodic news-notification poll. Idempotent: re-scheduling on
 * every app start is harmless. The worker self-gates on session + the
 * background-sync / notifications preferences, so it is safe to enqueue even
 * while signed out.
 */
object NewsSyncScheduler {

    // Internal so the wiring test can look the work up by the name the app uses.
    internal const val WORK_NAME = "studapp_news_poll"

    /** Interval while the site names none. */
    internal const val DEFAULT_INTERVAL_MINUTES = 30

    /** WorkManager runs a periodic job at most every 15 minutes. */
    internal const val MIN_INTERVAL_MINUTES = 15

    /**
     * Without [intervalMinutes] (the app start, no site known yet) a poll that
     * is already scheduled stays as it is (KEEP), otherwise one with the
     * default interval is enqueued. With it – the session's site
     * (`sync.backgroundIntervalMinutes` in its discovery), or the default where
     * the site names none – the poll takes that interval (UPDATE keeps the
     * time it was first enqueued, so the next run is not pushed back).
     */
    fun schedule(context: Context, intervalMinutes: Int? = null) {
        val minutes = intervalMinutes?.coerceAtLeast(MIN_INTERVAL_MINUTES) ?: DEFAULT_INTERVAL_MINUTES
        val request = PeriodicWorkRequestBuilder<NewsNotificationWorker>(minutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            if (intervalMinutes == null) ExistingPeriodicWorkPolicy.KEEP else ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    /** Stops the poll, a running one included; sign-out calls this before its wipe. */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
