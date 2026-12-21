// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.studapp2.open.MainActivity
import de.studapp2.open.R

/**
 * The line under the news notification's title, named after the courses as on
 * iOS: one course by its name, two or three as a list, more as a count. Names
 * are used only when every course in [courseIds] resolved to one of [courseNames]
 * from the local cache; otherwise – and for news outside any course – the
 * count. Only course names: never a title or the content of an item.
 */
internal fun newsNotificationText(resources: Resources, courseIds: Set<String>, courseNames: List<String>): String {
    val count = courseIds.size
    val names = courseNames.sorted()
    return when {
        names.size != count || count == 0 || count > MAX_NAMED_COURSES ->
            resources.getQuantityString(R.plurals.news_notif_text, count.coerceAtLeast(1), count.coerceAtLeast(1))
        count == 1 -> resources.getString(R.string.news_notif_text_course, names.single())
        else -> resources.getString(
            R.string.news_notif_text_courses,
            names.joinToString(", ") { resources.getString(R.string.news_notif_course_quoted, it) },
        )
    }
}

/** Up to this many courses are named; more are counted, as on iOS. */
private const val MAX_NAMED_COURSES = 3

/**
 * Posts the local "new in your courses" notification (on-device delivery, no
 * server token). Pure local notifications via [NotificationManagerCompat];
 * tapping opens the app.
 */
class NewsNotifier(private val context: Context) {

    /**
     * Posts a summary for [activityCount] new items in the courses [courseIds],
     * named by [courseNames] (see [newsNotificationText]). A locked screen shows
     * only the counts: course names are course data.
     */
    fun notifyNews(activityCount: Int, courseIds: Set<String>, courseNames: List<String>) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel()

        val title = context.resources.getQuantityString(
            R.plurals.news_notif_title,
            activityCount,
            activityCount,
        )
        val text = newsNotificationText(context.resources, courseIds, courseNames)
        val countOnly = newsNotificationText(context.resources, courseIds, emptyList())
        val tap = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(countOnly)
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()

        try {
            manager.notify(NOTIF_ID, notification)
        } catch (ignored: SecurityException) {
            // POST_NOTIFICATIONS not granted at runtime → silently skip.
        }
    }

    /**
     * Posts the "place confirmed" summary for the courses [courseTitles] whose
     * enrolment came through. One course is named, several are counted: a
     * locked screen shows the counts only, as for the news.
     */
    fun notifyEnrolments(courseTitles: List<String>) {
        if (courseTitles.isEmpty()) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel()

        val count = courseTitles.size
        val title = context.resources.getQuantityString(R.plurals.enrolment_notif_title, count, count)
        val countOnly = context.resources.getQuantityString(R.plurals.enrolment_notif_text, count, count)
        val text = if (count == 1) {
            context.getString(R.string.enrolment_notif_text_course, courseTitles.single())
        } else {
            countOnly
        }
        val tap = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(countOnly)
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(text)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()

        try {
            manager.notify(ENROLMENT_NOTIF_ID, notification)
        } catch (ignored: SecurityException) {
            // POST_NOTIFICATIONS not granted at runtime → silently skip.
        }
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.news_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = context.getString(R.string.news_channel_desc) },
            )
        }
    }

    private companion object {
        const val CHANNEL_ID = "studapp_news"
        const val NOTIF_ID = 4201

        /** Its own id, so a confirmed place does not replace the news summary. */
        const val ENROLMENT_NOTIF_ID = 4202
    }
}
