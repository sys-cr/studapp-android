// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import de.studapp2.open.core.domain.Announcement
import de.studapp2.open.feature.courses.AnnouncementEditor
import de.studapp2.open.feature.courses.CoursesViewModel
import de.studapp2.open.feature.messages.ComposeCallbacks
import de.studapp2.open.feature.messages.ComposeDraft
import de.studapp2.open.feature.messages.ComposeMessageContent
import de.studapp2.open.feature.messages.ComposePrefill
import de.studapp2.open.feature.messages.RecipientSearchState
import de.studapp2.open.feature.messages.RecipientSearchUi
import de.studapp2.open.feature.messages.SendState
import de.studapp2.open.ui.components.BottomBarCover
import de.studapp2.open.ui.components.LocalBottomBarCover
import de.studapp2.open.ui.theme.StudAppTheme
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A tap on a tab would drop an unsent text, so the composers take the tab bar away. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "de")
class ComposerCoversTabsTest {

    @get:Rule
    val compose = createComposeRule()

    private val cover = BottomBarCover()
    private var isOpen by mutableStateOf(false)

    @Test
    fun theMessageComposerCoversTheTabsWhileItIsOpen() = assertCoversWhileOpen {
        ComposeMessageContent(
            draft = ComposeDraft(ComposePrefill()),
            recipients = RecipientSearchUi("", RecipientSearchState(), {}, {}),
            sendState = SendState.Idle,
            callbacks = ComposeCallbacks({}, {}, {}),
        )
    }

    @Test
    fun theLecturerComposerCoversTheTabsWhileItIsOpen() {
        val viewModel = CoursesViewModel(
            courseRepository = mockk(relaxed = true),
            semesterRepository = mockk(relaxed = true),
            announcementRepository = mockk(relaxed = true),
            eventRepository = mockk(relaxed = true),
            messageRepository = mockk(relaxed = true),
            appPreferences = mockk(relaxed = true),
            orgId = "org",
        )
        val announcement = Announcement("n1", "Titel", "Text", 0L, null, null, courseId = "c1", orgId = "org")
        assertCoversWhileOpen { AnnouncementEditor(viewModel, announcement, onClose = {}) }
    }

    private fun assertCoversWhileOpen(composer: @Composable () -> Unit) {
        compose.setContent {
            StudAppTheme { CompositionLocalProvider(LocalBottomBarCover provides cover) { if (isOpen) composer() } }
        }
        listOf(false, true, false).forEach { open ->
            isOpen = open
            compose.waitForIdle()
            assertEquals(open, cover.isActive)
        }
    }
}
