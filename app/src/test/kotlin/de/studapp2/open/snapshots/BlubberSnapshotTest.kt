// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.ContentReport
import de.studapp2.open.core.domain.blubber.BlubberComment
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberOutboxItem
import de.studapp2.open.core.domain.blubber.BlubberOutboxState
import de.studapp2.open.core.domain.blubber.BlubberRange
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.domain.blubber.BlubberTimelineRow
import de.studapp2.open.feature.blubber.BlubberChannelActions
import de.studapp2.open.feature.blubber.BlubberChannelContent
import de.studapp2.open.feature.blubber.BlubberChannelItem
import de.studapp2.open.feature.blubber.BlubberChannelUiState
import de.studapp2.open.feature.blubber.BlubberListActions
import de.studapp2.open.feature.blubber.BlubberListContent
import de.studapp2.open.feature.blubber.BlubberListSection
import de.studapp2.open.feature.blubber.BlubberListUiState
import de.studapp2.open.feature.blubber.BlubberRowCallbacks
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The chat surfaces in light and dark at both type sizes, in German like the
 * iOS reference images, with the same sample conversation.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "de-rDE-" + RobolectricDeviceQualifiers.Pixel5)
class BlubberSnapshotTest {

    @Test
    fun blubberList() = snapshotMatrix("blubber_list") { list(BlubberListUiState.Loaded(sections())) }

    @Test
    fun blubberListLoading() = snapshotMatrix("blubber_list_loading") {
        // The spinner never settles; in inspection mode it draws a still frame.
        CompositionLocalProvider(LocalInspectionMode provides true) { list(BlubberListUiState.Loading) }
    }

    @Test
    fun blubberListEmpty() = snapshotMatrix("blubber_list_empty") { list(BlubberListUiState.Loaded(emptyList())) }

    @Test
    fun blubberListError() = snapshotMatrix("blubber_list_error") { list(BlubberListUiState.Error) }

    @Test
    fun blubberListSearchEmpty() = snapshotMatrix("blubber_list_search_empty") {
        list(BlubberListUiState.Loaded(sections()), searchText = "Mensa", searchResults = emptyList())
    }

    @Test
    fun blubberChannel() = snapshotMatrix("blubber_channel") {
        channel(
            thread = thread(COURSE_THREAD, "Mediävistik II", BlubberContextType.COURSE),
            state = BlubberChannelUiState(
                rows = conversation(),
                hasLoadedOnce = true,
                currentUserId = ME,
                mediaHost = HOST,
                reportTo = ContentReport.Recipient("support@studip.example.org"),
            ),
        )
    }

    @Test
    fun blubberChannelSending() = snapshotMatrix("blubber_channel_sending") {
        channel(
            thread = thread(BlubberThread.GLOBAL_STREAM_ID, "Globaler Blubber", BlubberContextType.PUBLIC),
            state = BlubberChannelUiState(
                rows = listOf(
                    own("o1", "Bis morgen!", minutesAgo = 3),
                    outbox("q1", "Ich bring die Mitschrift mit.", BlubberOutboxState.Sending, minutesAgo = 1),
                    outbox("q2", "Und die Übungsblätter.", BlubberOutboxState.Failed(status = 422), minutesAgo = 0),
                ),
                hasLoadedOnce = true,
                historyExhausted = true,
                currentUserId = ME,
            ),
            draft = "Bis morgen!",
            isEditing = true,
        )
    }

    @Test
    fun blubberChannelEmpty() = snapshotMatrix("blubber_channel_empty") {
        channel(
            thread = thread("t-empty", "Lerngruppe Algorithmen", BlubberContextType.PRIVATE),
            state = BlubberChannelUiState(hasLoadedOnce = true, historyExhausted = true, currentUserId = ME),
        )
    }

    @Test
    fun blubberChannelUnavailable() = snapshotMatrix("blubber_channel_unavailable") {
        channel(
            thread = thread(COURSE_THREAD, "Mediävistik II", BlubberContextType.COURSE),
            state = BlubberChannelUiState(isUnavailable = true, hasLoadedOnce = true, currentUserId = ME),
        )
    }

    @Composable
    private fun list(
        state: BlubberListUiState,
        searchText: String = "",
        searchResults: List<BlubberChannelItem>? = null,
    ) {
        BlubberListContent(
            state = state,
            searchText = searchText,
            searchResults = searchResults,
            actions = BlubberListActions(
                onChannelClick = {},
                onSearchChange = {},
                onClearSearch = {},
                onRefresh = {},
                onNewChat = {},
                onClose = {},
            ),
        )
    }

    @Composable
    private fun channel(
        thread: BlubberThread,
        state: BlubberChannelUiState,
        draft: String = "",
        isEditing: Boolean = false,
    ) {
        BlubberChannelContent(
            state = state,
            thread = thread,
            draft = draft,
            isEditing = isEditing,
            scrollTarget = null,
            backTitle = "Blubber",
            actions = BlubberChannelActions(onBack = {}),
            rowCallbacks = BlubberRowCallbacks(onEdit = {}, onDelete = {}, onRetry = {}, onDiscard = {}),
        )
    }

    /** The iOS sample conversation: a gap, two read messages, the divider, three new ones. */
    private fun conversation(): List<BlubberTimelineRow> = listOf(
        BlubberTimelineRow.Gap(BlubberRange(from = at(DAYS_119), to = at(DAYS_100))),
        foreign("c1", "Lena Testfeld", "Hat jemand die Folien von <strong>Kapitel 4</strong> schon?", 180),
        own("c2", "Liegen im Dateibereich unter <em>Materialien</em>.", minutesAgo = 170),
        BlubberTimelineRow.UnreadDivider(3),
        foreign(
            "c3",
            "Alex Muster",
            "Danke! Übungsblatt 3, Aufgabe 2(b) ist kniffliger als gedacht:" +
                "<ul><li>Induktion</li><li>Randfall n = 0</li></ul>",
            45,
        ),
        foreign(
            "c4",
            "Timo Beispiel",
            "Treffen wir uns Mittwoch im Lernraum? <a href=\"https://studip.example.org/\">Raumplan</a>",
            30,
        ),
        foreign(
            "c5",
            "Alex Muster",
            "Bei mir läuft's so, vielleicht hilft euch das auch." +
                "<img src=\"https://$HOST/sendfile.php?id=1\">",
            5,
        ),
    )

    private fun foreign(id: String, author: String, html: String, minutesAgo: Int) =
        BlubberTimelineRow.Comment(comment(id, author, authorId = "u-$id", html = html, minutesAgo = minutesAgo))

    private fun own(id: String, html: String, minutesAgo: Int) =
        BlubberTimelineRow.Comment(comment(id, "Ich", authorId = ME, html = html, minutesAgo = minutesAgo))

    private fun comment(id: String, author: String, authorId: String, html: String, minutesAgo: Int) = BlubberComment(
        id = id,
        orgId = ORG,
        threadId = COURSE_THREAD,
        authorId = authorId,
        authorName = author,
        bodyHtml = html,
        bodyPlain = html,
        contentRaw = html,
        isWritable = authorId == ME,
        mkdate = at(minutesAgo * MINUTE),
        chdate = at(minutesAgo * MINUTE),
    )

    private fun outbox(id: String, text: String, state: BlubberOutboxState, minutesAgo: Int) =
        BlubberTimelineRow.Outbox(
            BlubberOutboxItem(
                id = id,
                orgId = ORG,
                threadId = COURSE_THREAD,
                authorId = ME,
                content = text,
                createdAt = at(minutesAgo * MINUTE),
                state = state,
            ),
        )

    /** The iOS sample list: public channels, a direct chat, courses in their colour, an institute. */
    private fun sections() = listOf(publicSection(), privateSection()) + courseAndInstituteSections()

    private fun publicSection() = BlubberListSection(
        contextType = BlubberContextType.PUBLIC,
        items = listOf(
            item(
                BlubberThread.GLOBAL_STREAM_ID,
                "Globaler Blubber",
                BlubberContextType.PUBLIC,
                0,
                "Tipp: Lernraum E022 ist heute frei.",
                minutesAgo = 50 * 60,
            ),
            item(
                "t-kira",
                "Blubber von Kira Striebitz",
                BlubberContextType.PUBLIC,
                0,
                "Mit Voranmeldung oder einfach hingehen?",
                minutesAgo = 26 * 60 * 60,
            ),
        ),
    )

    private fun privateSection() = BlubberListSection(
        contextType = BlubberContextType.PRIVATE,
        items = listOf(
            item(
                "t-lern",
                "Lerngruppe Algorithmen",
                BlubberContextType.PRIVATE,
                1,
                "Donnerstag passt mir gut.",
                minutesAgo = 60,
            ),
        ),
    )

    private fun courseAndInstituteSections() = listOf(
        BlubberListSection(
            contextType = BlubberContextType.COURSE,
            items = listOf(
                item(
                    COURSE_THREAD,
                    "Mediävistik II",
                    BlubberContextType.COURSE,
                    6,
                    "Bei mir läuft's so, vielleicht hilft euch das auch.",
                    minutesAgo = 5,
                    colorGroup = 3,
                ),
                item(
                    "t-trans",
                    "Translation I",
                    BlubberContextType.COURSE,
                    0,
                    "Treffen wir uns vor der Vorlesung kurz vorm Hörsaal?",
                    minutesAgo = 27 * 60,
                    colorGroup = 6,
                ),
            ),
        ),
        BlubberListSection(
            contextType = BlubberContextType.INSTITUTE,
            items = listOf(
                item(
                    "t-inst",
                    "Institut für Germanistik",
                    BlubberContextType.INSTITUTE,
                    0,
                    "Sprechstunden der Woche hängen am Sekretariat aus.",
                    minutesAgo = 30 * 60,
                ),
            ),
        ),
    )

    @Suppress("LongParameterList")
    private fun item(
        id: String,
        name: String,
        kind: BlubberContextType,
        unread: Int,
        preview: String,
        minutesAgo: Int,
        colorGroup: Int? = null,
    ) = BlubberChannelItem(
        thread = thread(id, name, kind).copy(latestActivity = at(minutesAgo * MINUTE)),
        unreadCount = unread,
        previewText = preview,
        colorGroup = colorGroup,
    )

    private fun thread(id: String, name: String, kind: BlubberContextType) = BlubberThread(
        id = id,
        orgId = ORG,
        contextType = kind,
        contextId = if (kind == BlubberContextType.COURSE) "course-$id" else null,
        name = name,
        bodyHtml = null,
        isCommentable = true,
        isWritable = false,
        isFollowed = false,
        latestActivity = NOW,
        mkdate = SnapshotFixtures.START,
        chdate = SnapshotFixtures.START,
    )

    /** Seconds [secondsAgo] before the snapshot's "now". */
    private fun at(secondsAgo: Long): Long = NOW - secondsAgo

    private fun at(secondsAgo: Int): Long = at(secondsAgo.toLong())

    private companion object {
        const val ORG = "demo"
        const val ME = "me"
        const val HOST = "studip.example.org"
        const val COURSE_THREAD = "t-mediaev"
        const val MINUTE = 60

        /** The snapshot's "now": five hours after the fixtures' reference time. */
        const val NOW = SnapshotFixtures.START + 5 * 3_600L
        const val DAYS_100 = 100 * 86_400L
        const val DAYS_119 = 119 * 86_400L
    }
}
