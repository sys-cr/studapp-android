// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.reminders

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import de.studapp2.open.core.domain.SessionReminderLeadTime
import de.studapp2.open.core.domain.SessionReminderPlan
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.EventRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Renews the reminders whenever the stored sessions or the choice change –
 * after every sync, on sign-in and when the switch or lead time moves – so no
 * code path that loads sessions has to remember to call it. Without the
 * notification permission nothing is planned.
 */
class SessionReminderSync(
    private val context: Context,
    private val prefs: AppPreferences,
    private val scheduler: SessionReminderScheduler,
) {
    /** Runs until cancelled, planning the reminders of [orgId]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run(orgId: String, events: EventRepository) {
        combine(prefs.sessionRemindersEnabled, prefs.sessionReminderLeadMinutes) { on, lead -> on to lead }
            .distinctUntilChanged()
            .flatMapLatest { (on, lead) ->
                if (!on) {
                    flowOf(emptyList())
                } else {
                    val now = System.currentTimeMillis() / 1000
                    val leadTime = SessionReminderLeadTime.fromMinutes(lead)
                    events.getEventsInRange(now, now + SessionReminderPlan.HORIZON_SECONDS + leadTime.seconds, orgId)
                        .map { list ->
                            SessionReminderPlan.reminders(list, System.currentTimeMillis() / 1000, leadTime)
                        }
                }
            }
            .distinctUntilChanged()
            .collectLatest { plan ->
                // A sync writes in bursts; wait for it to settle before planning.
                delay(SETTLE_MILLIS)
                if (plan.isEmpty() || !NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                    scheduler.clear()
                } else {
                    scheduler.replace(plan)
                }
            }
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
    }
}
