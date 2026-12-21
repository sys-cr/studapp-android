// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.widget

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import de.studapp2.open.MainActivity
import de.studapp2.open.R
import de.studapp2.open.core.domain.EventTitleCleaner
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.entity.EventEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

/**
 * Home-screen "next event" widget (Android pendant to the iOS
 * NextEvent widget). Reads the soonest upcoming event for the logged-in org
 * from Room and renders title + start time. Read-only, no network.
 *
 * The widget draws again whenever the stored events change ([followStoredEvents])
 * and once more when the shown event ends ([NextEventWidgetRefreshWorker]), so an
 * ended event does not stay until Glance's own half-hourly refresh.
 */
class NextEventWidget : GlanceAppWidget() {

    internal data class WidgetState(
        val title: String?,
        val whenText: String?,
    ) {
        companion object {
            val EMPTY = WidgetState(null, null)
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = shownState(loadState(context))
        provideContent {
            GlanceTheme {
                Column(
                    // A tap opens the app, as on iOS.
                    modifier = GlanceModifier.fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .padding(16.dp)
                        .clickable(actionStartActivity<MainActivity>()),
                ) {
                    Text(
                        text = context.getString(R.string.widget_next_event_title),
                        style = TextStyle(fontWeight = FontWeight.Bold),
                    )
                    if (state.title != null) {
                        Text(text = state.title)
                        state.whenText?.let { Text(text = it) }
                    } else {
                        Text(text = context.getString(R.string.widget_next_event_empty))
                    }
                }
            }
        }
    }

    /**
     * Loads the next upcoming event for the current session from Room (no
     * network). Null when reading failed, as opposed to [WidgetState.EMPTY] when
     * there is nothing to show.
     */
    private suspend fun loadState(context: Context): WidgetState? = suspendCatching {
        val koin = GlobalContext.get()
        val session = koin.get<SessionStateRepository>().observeSession().first()
            ?: return@suspendCatching WidgetState.EMPTY
        val db = koin.get<AppDatabase>()
        val now = System.currentTimeMillis() / 1000
        val event = nextWidgetEvent(
            db.eventDao().getInRange(now, now + HORIZON_SECONDS, session.orgId).first(),
            now,
        ) ?: return@suspendCatching WidgetState.EMPTY
        NextEventWidgetRefreshWorker.scheduleAt(context, event.end, now)
        WidgetState(
            // Strip the internal Stud.IP course code from the widget title too.
            title = event.title?.let { EventTitleCleaner.clean(it) },
            whenText = DateUtils.formatDateTime(
                context,
                event.start * 1000,
                DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_TIME,
            ),
        )
    }.getOrNull()

    companion object {
        private const val HORIZON_SECONDS = 14L * 24 * 3600
        private const val SETTLE_MILLIS = 1_000L

        // What the widget drew last in this process. Kept in memory only, so no
        // course data is written outside the database the sign-out wipes.
        @Volatile
        private var lastShown: WidgetState? = null

        /**
         * The state to draw: [loaded] when reading succeeded, otherwise the last
         * state shown, so a failed read does not blank an appointment that is
         * still valid.
         */
        internal fun shownState(loaded: WidgetState?): WidgetState {
            if (loaded != null) lastShown = loaded
            return loaded ?: lastShown ?: WidgetState.EMPTY
        }

        /**
         * Redraws the widget whenever the stored events of [orgId] change: on
         * sign-in and after every sync. Runs until cancelled.
         */
        suspend fun followStoredEvents(context: Context, orgId: String, events: EventRepository) {
            val now = System.currentTimeMillis() / 1000
            events.getEventsInRange(now, now + HORIZON_SECONDS, orgId)
                .distinctUntilChanged()
                .collectLatest {
                    // A sync writes in bursts; wait for it to settle before drawing.
                    delay(SETTLE_MILLIS)
                    suspendCatching { NextEventWidget().updateAll(context) }
                }
        }
    }
}

/** The event the widget shows: the soonest stored one that is neither cancelled nor over at [now]. */
internal fun nextWidgetEvent(events: List<EventEntity>, now: Long): EventEntity? =
    events.sortedBy { it.start }.firstOrNull { !it.isCancelled && it.end > now }

/** Draws [NextEventWidget] again; scheduled for the end of the event it shows. */
class NextEventWidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        suspendCatching { NextEventWidget().updateAll(applicationContext) }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "next-event-widget-refresh"

        /** Plans one redraw at [endSeconds]; a later plan replaces it. Carries no event data. */
        fun scheduleAt(context: Context, endSeconds: Long, nowSeconds: Long) {
            val request = OneTimeWorkRequestBuilder<NextEventWidgetRefreshWorker>()
                .setInitialDelay((endSeconds - nowSeconds).coerceAtLeast(0) + 1, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}

/** Glance receiver hosting [NextEventWidget]. Declared in the manifest. */
class NextEventWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextEventWidget()
}
