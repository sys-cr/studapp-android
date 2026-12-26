// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.ForumHomeWidget
import de.studapp2.open.ForumOverviewCardHost
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.forum.ForumDiscussion
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumQuote
import de.studapp2.open.core.domain.forum.ForumReactionTally
import de.studapp2.open.feature.courses.CoursesUiState
import de.studapp2.open.feature.courses.MyCoursesContent
import de.studapp2.open.feature.forum.ForumCourseCard
import de.studapp2.open.feature.forum.ForumListActions
import de.studapp2.open.feature.forum.ForumListContent
import de.studapp2.open.feature.forum.ForumListContentView
import de.studapp2.open.feature.forum.ForumListUiState
import de.studapp2.open.feature.forum.ForumOverviewActions
import de.studapp2.open.feature.forum.ForumOverviewContent
import de.studapp2.open.feature.forum.ForumOverviewContentView
import de.studapp2.open.feature.forum.ForumOverviewEmpty
import de.studapp2.open.feature.forum.ForumOverviewUiState
import de.studapp2.open.feature.forum.ForumPostingItem
import de.studapp2.open.feature.forum.ForumScope
import de.studapp2.open.feature.forum.ForumThreadActions
import de.studapp2.open.feature.forum.ForumThreadContent
import de.studapp2.open.feature.forum.ForumThreadContentView
import de.studapp2.open.feature.forum.ForumThreadItem
import de.studapp2.open.feature.forum.ForumThreadUiState
import de.studapp2.open.ui.theme.Spacing
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The forum in light and dark at both type sizes, with made-up threads and people. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class ForumSnapshotTest {

    @Test
    fun forumList() = snapshotMatrix("forum_list") {
        ForumListContentView(
            state = ForumListUiState(ForumListContent.Threads(threads(), empty = null, isStale = true)),
            actions = ForumListActions(),
        )
    }

    @Test
    fun forumOverview() = snapshotMatrix("forum_overview") {
        val courses = listOf("Analysis II", "Softwaretechnik", "Lerngruppe Statistik")
        ForumOverviewContentView(
            state = ForumOverviewUiState(
                content = ForumOverviewContent.Threads(
                    threads().zip(courses) { item, course -> item.copy(courseTitle = course) },
                    empty = null,
                    webOnlyCourses = 2,
                ),
            ),
            actions = ForumOverviewActions(),
        )
    }

    @Test
    fun forumHomeWidget() = snapshotMatrix("home_forum") {
        // Three of four threads, a long title and course cut short, then the widget without any and without an answer.
        val courses = listOf("Analysis II", "Analysis II", "Einführung in die Literaturwissenschaft des Mittelalters")
        val threads = threads().zip(courses) { item, course -> item.copy(courseTitle = course) }
        val contents = listOf(
            ForumOverviewContent.Threads(threads + threads.first(), empty = null),
            ForumOverviewContent.Threads(emptyList(), ForumOverviewEmpty.NoThreads),
            ForumOverviewContent.Error,
        )
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
            contents.forEach { ForumHomeWidget(it, onOpen = {}) }
        }
    }

    @Test
    fun forumOverviewNothingSubscribed() = snapshotMatrix("forum_overview_empty") {
        ForumOverviewContentView(
            state = ForumOverviewUiState(
                content = ForumOverviewContent.Threads(
                    emptyList(),
                    ForumOverviewEmpty.NothingSubscribed,
                    webOnlyCourses = 1,
                ),
                scope = ForumScope.Subscribed,
            ),
            actions = ForumOverviewActions(),
        )
    }

    @Test
    fun forumOverviewWebOnly() = snapshotMatrix("forum_overview_web_only") {
        ForumOverviewContentView(ForumOverviewUiState(ForumOverviewContent.WebOnly), ForumOverviewActions())
    }

    @Test
    fun coursesWithForum() = snapshotMatrix("courses_forum_card") {
        MyCoursesContent(
            state = CoursesUiState.Loaded(SnapshotFixtures.courses),
            semesters = listOf(SnapshotFixtures.semester),
            selectedSemester = SnapshotFixtures.semester,
            onSemesterSelect = {},
            onRefresh = {},
            onCourseClick = {},
            header = { ForumOverviewCardHost(onOpen = {}) },
        )
    }

    @Test
    fun forumThread() = snapshotMatrix("forum_thread") {
        ForumThreadContentView(
            state = ForumThreadUiState(
                title = "Frage zu Blatt 3",
                canReply = true,
                content = ForumThreadContent.Postings(postings(), empty = null),
                quote = ForumQuote("p1", "Kim Beispiel", "Hat jemand Aufgabe 2b verstanden?"),
                reportTo = ContentReport.Recipient("support@uni.example"),
            ),
            draft = "Danke, das hat geholfen!",
            actions = ForumThreadActions(),
        )
    }

    @Test
    fun forumClosedThread() = snapshotMatrix("forum_thread_closed") {
        ForumThreadContentView(
            state = ForumThreadUiState(
                title = "Regeln für dieses Forum",
                isClosed = true,
                content = ForumThreadContent.Postings(postings().takeLast(1), empty = null),
            ),
            draft = "",
            actions = ForumThreadActions(),
        )
    }

    @Test
    fun forumCourseCard() = snapshotMatrix("forum_card") {
        // On the course page the tile stands in a scrolling column.
        Column(Modifier.verticalScroll(rememberScrollState())) { ForumCourseCard(onOpen = {}) }
    }

    @Test
    fun forumFallback() = snapshotMatrix("forum_fallback") {
        ForumListContentView(
            state = ForumListUiState(ForumListContent.WebFallback),
            actions = ForumListActions(onOpenWeb = {}),
        )
    }

    @Test
    fun forumError() = snapshotMatrix("forum_error") {
        ForumThreadContentView(
            state = ForumThreadUiState(title = "Frage zu Blatt 3", content = ForumThreadContent.Error),
            draft = "",
            actions = ForumThreadActions(onOpenWeb = {}),
        )
    }

    private fun threads() = listOf(
        ForumThreadItem(
            thread("d1", "Regeln für dieses Forum").copy(isSticky = true, isClosed = true, typeName = "Regeln"),
            postingsCount = 5,
            unreadCount = 0,
        ),
        ForumThreadItem(
            thread("d2", "Frage zu Blatt 3").copy(typeName = "Fragen", authorName = "Kim Beispiel"),
            postingsCount = 5,
            unreadCount = 2,
        ),
        ForumThreadItem(
            thread("d3", "Wer sucht noch eine Lerngruppe für die Klausur im Februar?"),
            postingsCount = 14,
            unreadCount = 0,
        ),
    )

    private fun thread(id: String, title: String) = ForumDiscussion(
        id = id,
        orgId = "demo",
        courseId = "c1",
        title = title,
        isSticky = false,
        isClosed = false,
        authorId = null,
        authorName = null,
        typeName = null,
        postingsCount = 5,
        unreadCount = 0,
        recentActivity = SnapshotFixtures.START,
        mkdate = SnapshotFixtures.START,
        chdate = SnapshotFixtures.START,
    )

    private fun postings() = listOf(
        ForumPostingItem(
            posting("p1", "Kim Beispiel", "<p>Hat jemand Aufgabe <strong>2b</strong> verstanden?</p>"),
            tallies = listOf(ForumReactionTally("👍", 3, isMine = true), ForumReactionTally("🚀", 1, isMine = false)),
        ),
        ForumPostingItem(
            posting(
                "p2",
                null,
                "<blockquote><p><strong>Kim Beispiel:</strong></p><p>Hat jemand Aufgabe 2b verstanden?</p>" +
                    "</blockquote><p>Nutze das Majorantenkriterium.</p>",
            ).copy(isAnonymous = true),
            tallies = emptyList(),
        ),
    )

    private fun posting(id: String, author: String?, html: String) = ForumPosting(
        id = id,
        orgId = "demo",
        discussionId = "d2",
        parentId = null,
        bodyHtml = html,
        bodyPlain = "",
        isAnonymous = false,
        authorId = null,
        authorName = author,
        reactions = emptyList(),
        mkdate = SnapshotFixtures.START,
        chdate = SnapshotFixtures.START,
    )
}
