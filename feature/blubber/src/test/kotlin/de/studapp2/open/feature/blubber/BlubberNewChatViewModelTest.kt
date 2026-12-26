// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.blubber.BlubberChatCreation
import de.studapp2.open.core.domain.blubber.BlubberChatPerson
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.domain.blubber.BlubberThread
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import de.studapp2.open.data.sync.blubber.BlubberStartResult
import io.mockk.coEvery
import io.mockk.coVerify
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
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { conversations.unfinishedChat(ORG) } returns null
    }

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

        assertEquals(listOf("a", "b"), attempts[0].participants.map { it.id })
        assertEquals(listOf("b"), attempts[1].participants.map { it.id })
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
    fun `the first message is final once the server may hold it`() = runTest {
        val open = unfinished.copy(threadId = null, invited = false)
        val requested = open.copy(creation = BlubberChatCreation("Hallo", emptySet()))
        val expected = mapOf(open to "Anders", requested to "Hallo", open.copy(threadId = "t1") to "Hallo")
        expected.forEach { (draft, message) ->
            coEvery { conversations.unfinishedChat(ORG) } returns draft
            val viewModel = viewModel()
            advanceUntilIdle()

            viewModel.onMessageChange("Anders")

            assertEquals(message, viewModel.state.value.message)
        }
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

    @Test
    fun `a chat finished after the form was closed is not opened by the next one`() = runTest {
        coEvery { conversations.startPrivateChat(any(), ORG) } returns
            BlubberStartResult.Created(mockk<BlubberThread>())
        val viewModel = viewModel()
        viewModel.toggle(person("a"))
        viewModel.onMessageChange("Hallo")
        viewModel.start()
        viewModel.onClosed()
        advanceUntilIdle()

        viewModel.onOpened()

        assertEquals(BlubberNewChatUiState(), viewModel.state.value)
    }

    @Test
    fun `a chat finished while the form is open again is opened`() = runTest {
        val thread = mockk<BlubberThread>()
        coEvery { conversations.startPrivateChat(any(), ORG) } returns BlubberStartResult.Created(thread)
        val viewModel = viewModel()
        viewModel.toggle(person("a"))
        viewModel.onMessageChange("Hallo")
        viewModel.start()
        viewModel.onClosed()
        viewModel.onOpened()
        advanceUntilIdle()

        assertEquals(thread, viewModel.state.value.created)
    }

    @Test
    fun `a chat left unfinished comes back with what is final already`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished
        val attempts = mutableListOf<BlubberPrivateChatDraft>()
        coEvery { conversations.startPrivateChat(capture(attempts), ORG) } returns
            BlubberStartResult.Created(mockk<BlubberThread>())
        val viewModel = viewModel()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(listOf("Lena Testfeld"), state.chosen.map { it.fullName })
        assertEquals("Hallo", state.message)
        assertTrue(state.resumable && state.peopleLocked)

        viewModel.start()
        advanceUntilIdle()
        assertEquals(listOf(unfinished), attempts)
    }

    @Test
    fun `an attempt whose draft was removed leaves an empty form, not one to continue`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished
        coEvery { conversations.startPrivateChat(any(), ORG) } returns BlubberStartResult.Removed
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.start()
        advanceUntilIdle()

        assertEquals(BlubberNewChatUiState(), viewModel.state.value)
    }

    @Test
    fun `a chat already being written is not replaced by the unfinished one`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished
        val viewModel = viewModel()
        viewModel.onMessageChange("Neu")
        advanceUntilIdle()

        assertEquals("Neu", viewModel.state.value.message)
        assertFalse(viewModel.state.value.resumable)
    }

    @Test
    fun `discarding empties the form and forgets the chat`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.discard()
        advanceUntilIdle()

        assertEquals(BlubberNewChatUiState(), viewModel.state.value)
        coVerify { conversations.discardUnfinishedChat(ORG) }
    }

    @Test
    fun `a draft removed with the Blubber tile does not come back into the form`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onClosed()
        coEvery { conversations.unfinishedChat(ORG) } returns null

        viewModel.onOpened()
        advanceUntilIdle()

        assertEquals(BlubberNewChatUiState(), viewModel.state.value)
    }

    @Test
    fun `discarding a chat Stud IP has already asks first`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.requestDiscard()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.confirmsDiscard)
        coVerify(exactly = 0) { conversations.discardUnfinishedChat(ORG) }

        viewModel.cancelDiscard()
        assertFalse(viewModel.state.value.confirmsDiscard)
        assertEquals("Hallo", viewModel.state.value.message)
    }

    @Test
    fun `discarding a chat whose answer got lost asks first`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished.copy(
            threadId = null,
            invited = false,
            creation = BlubberChatCreation("Hallo", emptySet()),
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.requestDiscard()

        assertTrue(viewModel.state.value.confirmsDiscard)
    }

    @Test
    fun `discarding a chat that does not exist yet needs no question`() = runTest {
        coEvery { conversations.unfinishedChat(ORG) } returns unfinished.copy(threadId = null, invited = false)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.requestDiscard()
        advanceUntilIdle()

        assertEquals(BlubberNewChatUiState(), viewModel.state.value)
        coVerify { conversations.discardUnfinishedChat(ORG) }
    }

    private val unfinished = BlubberPrivateChatDraft(
        threadId = "t1",
        invited = true,
        participants = listOf(BlubberChatPerson("a", "Lena Testfeld")),
        message = "Hallo",
    )

    private fun viewModel() = BlubberNewChatViewModel(
        conversationService = conversations,
        userRepository = users,
        orgId = ORG,
    ).apply { onOpened() }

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
