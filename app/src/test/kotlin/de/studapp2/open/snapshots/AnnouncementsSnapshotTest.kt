// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.feature.announcements.AnnouncementsActions
import de.studapp2.open.feature.announcements.AnnouncementsContent
import de.studapp2.open.feature.announcements.AnnouncementsUiState
import de.studapp2.open.ui.components.StudAppAnnouncementDetail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference renders of the announcement feed and detail. Record with `recordRoborazziDebug`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class AnnouncementsSnapshotTest {

    private val loaded = AnnouncementsUiState.Loaded(Fixtures.feed)

    @Test
    fun list() = snapshotMatrix("announcements") { Feed(loaded) }

    @Test
    fun selection() = snapshotMatrix("announcements_selection") { Feed(loaded, selection = listOf("g1")) }

    @Test
    fun loading() = snapshotMatrix("announcements_loading") {
        // The endless spinner draws a still arc in inspection mode, so the capture can settle.
        CompositionLocalProvider(LocalInspectionMode provides true) { Feed(AnnouncementsUiState.Loading) }
    }

    @Test
    fun empty() = snapshotMatrix("announcements_empty") { Feed(AnnouncementsUiState.Loaded(emptyList())) }

    @Test
    fun searchWithoutMatches() = snapshotMatrix("announcements_search_empty") { Feed(loaded, query = "Mensa") }

    @Test
    fun error() = snapshotMatrix("announcements_error") { Feed(AnnouncementsUiState.Error) }

    @Test
    fun detail() = snapshotMatrix("announcement_detail") {
        StudAppAnnouncementDetail(announcement = Fixtures.feed.first(), backTitle = "Announcements", onBack = {})
    }

    @Test
    fun detailExpired() = snapshotMatrix("announcement_detail_expired") {
        StudAppAnnouncementDetail(
            announcement = Fixtures.feed.first().copy(expire = SnapshotFixtures.START - 60),
            backTitle = "Announcements",
            onBack = {},
        )
    }

    @Composable
    private fun Feed(state: AnnouncementsUiState, query: String = "", selection: List<String>? = null) {
        AnnouncementsContent(
            state = state,
            titles = SnapshotFixtures.courses.associate { it.id to it.displayTitle },
            actions = AnnouncementsActions(onBack = {}),
            initialQuery = query,
            initialSelection = selection,
        )
    }

    private object Fixtures {
        private const val DAY = 86_400L
        private val start = SnapshotFixtures.START

        /** University news and two courses; the first cluster has more than four entries. */
        val feed = listOf(
            news(
                "g1",
                "Library opening hours over the holidays",
                "<!--HTML--><p>The library closes on <strong>24 December</strong> and opens again on " +
                    "<a href=\"https://example.org/library\">7 January</a>.</p><ul><li>Lending: online</li>" +
                    "<li>Returns: drop box</li></ul>",
                start,
            ).copy(expire = start + 30 * DAY),
            news("g2", "New study rooms", "Book them in the portal.", start - DAY).copy(isRead = true),
            news("g3", "Sports courses", "Registration opens on Monday.", start - 2 * DAY),
            news("g4", "Survey on teaching", "", start - 3 * DAY).copy(isRead = true),
            news("g5", "Network maintenance", "Short outages on Saturday night.", start - 4 * DAY).copy(isRead = true),
            news("k1", "Exam registration open", "Register until Friday.", start - 3_600, course = "c1"),
            news("k2", "Slides for week 7", "Uploaded to the files.", start - 7_200, course = "c1").copy(isRead = true),
            news("k3", "No exercise on Monday", "", start - 90_000, course = "c2"),
        )

        private fun news(
            id: String,
            title: String,
            content: String,
            mkdate: Long,
            course: String? = null,
        ) = Announcement(id, title, content, mkdate, null, null, course, SnapshotFixtures.ORG)
    }
}
