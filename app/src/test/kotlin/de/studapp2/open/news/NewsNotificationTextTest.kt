// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.news

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.repository.CourseRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

/** The news notification names the courses as on iOS: one by name, two or three as a list, more as a count. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "de")
class NewsNotificationTextTest {

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val res get() = context.resources

    @Test
    fun oneCourseIsNamed() {
        assertEquals("in „Analysis I“", newsNotificationText(res, setOf("c1"), listOf("Analysis I")))
    }

    @Test
    fun twoOrThreeCoursesAreListed() {
        assertEquals(
            "in „Analysis I“, „Logik“",
            newsNotificationText(res, setOf("c1", "c2"), listOf("Logik", "Analysis I")),
        )
        assertEquals(
            "in „A“, „B“, „C“",
            newsNotificationText(res, setOf("c1", "c2", "c3"), listOf("C", "A", "B")),
        )
    }

    @Test
    fun moreCoursesAreCounted() {
        assertEquals(
            "in 4 Veranstaltungen",
            newsNotificationText(res, setOf("c1", "c2", "c3", "c4"), listOf("A", "B", "C", "D")),
        )
    }

    @Test
    fun aCourseMissingFromTheCacheMakesItACount() {
        assertEquals("in 2 Veranstaltungen", newsNotificationText(res, setOf("c1", "c2"), listOf("A")))
        assertEquals("in 1 Veranstaltung", newsNotificationText(res, setOf("c1"), emptyList()))
    }

    @Test
    fun newsOutsideAnyCourseCountsOne() {
        assertEquals("in 1 Veranstaltung", newsNotificationText(res, emptySet(), emptyList()))
    }

    @Test
    @Config(qualifiers = "en")
    fun englishTexts() {
        assertEquals("in “Logic”", newsNotificationText(res, setOf("c1"), listOf("Logic")))
        assertEquals("in “A”, “B”", newsNotificationText(res, setOf("c1", "c2"), listOf("B", "A")))
        assertEquals("in 5 courses", newsNotificationText(res, setOf("1", "2", "3", "4", "5"), emptyList()))
    }

    @Test
    fun namesComeFromTheCourseCacheOnly() = runBlocking {
        val courses = mockk<CourseRepository> {
            coEvery { getCourseById("c1", ORG) } returns course("c1", "Analysis I")
            coEvery { getCourseById("gone", ORG) } returns null
            coEvery { getCourseById("broken", ORG) } throws IOException("disk")
        }

        assertEquals(
            listOf(course("c1", "Analysis I").displayTitle),
            cachedCourseNames(courses, setOf("c1", "gone", "broken"), ORG),
        )
    }

    @Test
    fun theLockScreenShowsOnlyTheCount() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        NewsNotifier(context).notifyNews(2, setOf("c1"), listOf("Analysis I"))

        val posted = context.getSystemService(NotificationManager::class.java).activeNotifications.single().notification
        assertEquals("in „Analysis I“", posted.extras.getString(Notification.EXTRA_TEXT))
        assertEquals(NotificationCompat.VISIBILITY_PRIVATE, posted.visibility)
        assertEquals("in 1 Veranstaltung", posted.publicVersion.extras.getString(Notification.EXTRA_TEXT))
        assertEquals("2 neue Neuigkeiten", posted.publicVersion.extras.getString(Notification.EXTRA_TITLE))
    }

    private fun course(id: String, title: String) = Course(
        id = id,
        number = null,
        title = title,
        subtitle = null,
        description = null,
        courseType = null,
        location = null,
        semesterId = null,
        orgId = ORG,
    )

    private companion object {
        const val ORG = "org"
    }
}
