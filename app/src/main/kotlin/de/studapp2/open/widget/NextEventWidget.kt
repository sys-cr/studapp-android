// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.widget

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.entity.EventEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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
        val states = states(context)
        val initial = states.first()
        provideContent {
            // Collected here: a live Glance session answers an update by
            // recomposing, without running provideGlance again.
            val state by states.collectAsState(initial)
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
                    val title = state.title
                    if (title != null) {
                        Text(text = title)
                        state.whenText?.let { Text(text = it) }
                    } else {
                        Text(text = context.getString(R.string.widget_next_event_empty))
                    }
                }
            }
        }
    }

    /** What to draw, from the session and Room (no network), again whenever either changes or on [redraw]. */
    private fun states(context: Context): Flow<WidgetState> {
        val koin = GlobalContext.get()
        val events = nextEvents(
            redraws = redraws,
            session = koin.get<SessionStateRepository>().observeSession(),
            stored = { from, to, orgId -> koin.get<AppDatabase>().eventDao().getInRange(from, to, orgId) },
        )
        return events.map { read ->
            val state = suspendCatching {
                read?.let { it.event?.let { event -> drawn(context, event) } ?: WidgetState.EMPTY }
            }
            shownState(state.getOrNull())
        }
    }

    /** The texts for [event]; also plans the redraw for its end. */
    private fun drawn(context: Context, event: EventEntity): WidgetState {
        NextEventWidgetRefreshWorker.scheduleAt(context, event.end, System.currentTimeMillis() / 1000)
        return WidgetState(
            // Strip the internal Stud.IP course code from the widget title too.
            title = event.title?.let { EventTitleCleaner.clean(it) },
            whenText = DateUtils.formatDateTime(
                context,
                event.start * 1000,
                DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_SHOW_TIME,
            ),
        )
    }

    companion object {
        private const val SETTLE_MILLIS = 1_000L

        // Counts the requests to draw again, so a live session reads the clock anew.
        private val redraws = MutableStateFlow(0)

        /** Draws every placed widget again from what is stored now. */
        suspend fun redraw(context: Context) {
            redraws.update { it + 1 }
            NextEventWidget().updateAll(context)
        }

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
                    suspendCatching { redraw(context) }
                }
        }
    }
}

private const val HORIZON_SECONDS = 14L * 24 * 3600

/** A successful read; [event] is null when there is nothing to show. */
internal data class NextEventRead(val event: EventEntity?)

/**
 * The next event of the signed-in site, read again on each of [redraws] and
 * whenever the session or the [stored] events change; null when reading failed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun nextEvents(
    redraws: Flow<Int>,
    session: Flow<SessionState?>,
    stored: (from: Long, to: Long, orgId: String) -> Flow<List<EventEntity>>,
    nowSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
): Flow<NextEventRead?> = redraws.flatMapLatest {
    session.map { it?.orgId }.distinctUntilChanged().flatMapLatest { orgId ->
        val now = nowSeconds()
        if (orgId == null) {
            flowOf(NextEventRead(null))
        } else {
            stored(now, now + HORIZON_SECONDS, orgId).map { NextEventRead(nextWidgetEvent(it, nowSeconds())) }
        }
    }
        // The inner flow only: the next redraw reads again after a failure.
        .map<NextEventRead, NextEventRead?> { it }
        .catch { emit(null) }
}.distinctUntilChanged()

/** The event the widget shows: the soonest stored one that is neither cancelled nor over at [now]. */
internal fun nextWidgetEvent(events: List<EventEntity>, now: Long): EventEntity? =
    events.sortedBy { it.start }.firstOrNull { !it.isCancelled && it.end > now }

/** Draws [NextEventWidget] again; scheduled for the end of the event it shows. */
class NextEventWidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        suspendCatching { NextEventWidget.redraw(applicationContext) }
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
