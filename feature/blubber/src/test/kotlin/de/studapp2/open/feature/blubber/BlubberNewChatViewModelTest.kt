// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import de.studapp2.open.data.sync.blubber.BlubberPrivateChatDraft
import de.studapp2.open.data.sync.blubber.BlubberStartResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlubberNewChatViewModelTest {
    private val users = mockk<UserRepository>(relaxed = true)
    private val conversations = mockk<BlubberConversationService>(relaxed = true)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a tap on a hit chooses the person and a second tap takes them out again`() {
        val viewModel = viewModel()

        viewModel.toggle(person("a"))
        viewModel.toggle(person("b"))
        assertEquals(listOf("a", "b"), viewModel.state.value.chosen.map { it.id })

        viewModel.toggle(person("a"))
        assertEquals(listOf("b"), viewModel.state.value.chosen.map { it.id })
    }

    @Test
    fun `a chat needs a person and a first message`() {
        val viewModel = viewModel()
        assertFalse(viewModel.canStart())

        viewModel.toggle(person("a"))
        assertFalse(viewModel.canStart())

        viewModel.onMessageChange("Hallo")
        assertTrue(viewModel.canStart())
    }

    @Test
    fun `a retry invites only the people chosen now`() = runTest {
        val attempts = mutableListOf<BlubberPrivateChatDraft>()
        coEvery { conversations.startPrivateChat(capture(attempts), ORG) } answers {
            BlubberStartResult.Incomplete(attempts.last().copy(threadId = "t1"), status = 503)
        }
        val viewModel = viewModel()
        viewModel.toggle(person("a"))
        viewModel.toggle(person("b"))
        viewModel.onMessageChange("Hallo")
        viewModel.start()
        advanceUntilIdle()

        viewModel.remove(person("a"))
        viewModel.start()
        advanceUntilIdle()

        assertEquals(listOf("a", "b"), attempts[0].participantIds)
        assertEquals(listOf("b"), attempts[1].participantIds)
        assertEquals("t1", attempts[1].threadId)
    }

    @Test
    fun `what already went out cannot be changed for the retry`() = runTest {
        coEvery { conversations.startPrivateChat(any(), ORG) } answers {
            val draft = firstArg<BlubberPrivateChatDraft>()
            BlubberStartResult.Incomplete(draft.copy(threadId = "t1", invited = true, sent = true), status = 503)
        }
        val viewModel = viewModel()
        viewModel.toggle(person("a"))
        viewModel.onMessageChange("Hallo")
        viewModel.start()
        // Already while the attempt runs.
        viewModel.toggle(person("b"))
        advanceUntilIdle()

        viewModel.remove(person("a"))
        viewModel.toggle(person("b"))
        viewModel.onMessageChange("Anders")

        assertEquals(listOf("a"), viewModel.state.value.chosen.map { it.id })
        assertEquals("Hallo", viewModel.state.value.message)
        assertTrue(viewModel.state.value.invited)
        assertTrue(viewModel.canStart())
    }

    @Test
    fun `after the chat was opened the form is empty again`() = runTest {
        val thread = mockk<BlubberThread>()
        coEvery { conversations.startPrivateChat(any(), ORG) } returns BlubberStartResult.Created(thread)
        val viewModel = viewModel()
        viewModel.toggle(person("a"))
        viewModel.onMessageChange("Hallo")
        viewModel.start()
        advanceUntilIdle()
        assertEquals(thread, viewModel.state.value.created)

        viewModel.consumeCreated()

        assertEquals(BlubberNewChatUiState(), viewModel.state.value)
    }

    private fun viewModel() = BlubberNewChatViewModel(
        conversationService = conversations,
        userRepository = users,
        orgId = ORG,
    )

    private fun person(id: String) = UserProfile(
        id = id,
        username = id,
        fullName = id,
        firstName = id,
        lastName = id,
        email = null,
        avatarUrl = null,
        orgId = ORG,
    )

    private companion object {
        const val ORG = "demo"
    }
}
