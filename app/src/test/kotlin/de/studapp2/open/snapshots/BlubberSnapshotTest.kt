// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.blubber.BlubberContextType
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.feature.blubber.BlubberChannelItem
import de.studapp2.open.feature.blubber.BlubberListActions
import de.studapp2.open.feature.blubber.BlubberListContent
import de.studapp2.open.feature.blubber.BlubberListSection
import de.studapp2.open.feature.blubber.BlubberListUiState
import de.studapp2.open.ui.components.blubber.BlubberBubbleLabels
import de.studapp2.open.ui.components.blubber.BlubberComposer
import de.studapp2.open.ui.components.blubber.BlubberGapRow
import de.studapp2.open.ui.components.blubber.BlubberMessageBubble
import de.studapp2.open.ui.components.blubber.BlubberPersonAvatar
import de.studapp2.open.ui.components.blubber.BlubberSendState
import de.studapp2.open.ui.components.blubber.BlubberUnreadDivider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The chat surfaces in light and dark at both type sizes. The channel is
 * captured as its parts rather than the whole screen: the screen drives a
 * poll loop, which has no place in a snapshot.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class BlubberSnapshotTest {

    @Test
    fun blubberList() = snapshotMatrix("blubber_list") {
        BlubberListContent(
            state = BlubberListUiState.Loaded(sections()),
            searchText = "",
            searchResults = null,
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

    @Test
    fun blubberChannel() = snapshotMatrix("blubber_channel") {
        Column {
            BlubberGapRow(title = "Ältere Nachrichten laden", onClick = {}, periodText = "1. Mai – 3. Juni")
            BlubberUnreadDivider(text = "3 neue Nachrichten")
            BlubberMessageBubble(
                authorName = "Kira Striebitz",
                timestampText = "10:24",
                isOwn = false,
                labels = labels,
                avatar = { BlubberPersonAvatar(name = "Kira Striebitz") },
            ) {
                Text("Die Folien zu Kapitel 7 sind online.")
            }
            BlubberMessageBubble(
                authorName = null,
                timestampText = "10:31",
                isOwn = true,
                labels = labels,
            ) {
                Text("Danke, das hat geholfen!")
            }
            BlubberMessageBubble(
                authorName = null,
                timestampText = "10:33",
                isOwn = true,
                labels = labels,
                sendState = BlubberSendState.Failed,
                onRetry = {},
                onDiscard = {},
            ) {
                Text("Kommt die Übung am Freitag?")
            }
            BlubberComposer(
                text = "",
                onTextChange = {},
                placeholder = "Nachricht schreiben",
                sendLabel = "Senden",
                onSend = {},
            )
        }
    }

    private fun sections() = listOf(
        BlubberListSection(
            contextType = BlubberContextType.PUBLIC,
            items = listOf(
                item(BlubberThread.GLOBAL_STREAM_ID, "Stud.IP-weiter Stream", BlubberContextType.PUBLIC, 0),
            ),
        ),
        BlubberListSection(
            contextType = BlubberContextType.PRIVATE,
            items = listOf(item("t2", "Loretta Textor, ich", BlubberContextType.PRIVATE, 3)),
        ),
        BlubberListSection(
            contextType = BlubberContextType.COURSE,
            items = listOf(item("t3", "British Literature – Grundlagen", BlubberContextType.COURSE, 0)),
        ),
    )

    private fun item(id: String, name: String, kind: BlubberContextType, unread: Int) = BlubberChannelItem(
        thread = BlubberThread(
            id = id,
            orgId = "demo",
            contextType = kind,
            contextId = null,
            name = name,
            bodyHtml = null,
            isCommentable = true,
            isWritable = false,
            isFollowed = false,
            latestActivity = SnapshotFixtures.START,
            mkdate = SnapshotFixtures.START,
            chdate = SnapshotFixtures.START,
        ),
        unreadCount = unread,
        previewText = "Die Folien zu Kapitel 7 sind online.",
        colorGroup = null,
    )

    private val labels = BlubberBubbleLabels(
        sending = "Wird gesendet",
        failed = "Nicht gesendet",
        retry = "Erneut senden",
        discard = "Verwerfen",
    )
}
