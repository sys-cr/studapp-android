// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.ListWindow
import de.studapp2.open.core.repository.MessageRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MessagesWindowTest {

    private val repository = mockk<MessageRepository>(relaxed = true)
    private val hidden = MutableStateFlow<List<HiddenAuthor>>(emptyList())
    private val hiddenAuthors = mockk<HiddenAuthorRepository>(relaxed = true) {
        every { observe(any()) } returns hidden
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { repository.syncMessages(any()) } returns null
        every { repository.getUnreadCount(any()) } returns flowOf(0)
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun messages(count: Int) = (1..count).map {
        Message(
            id = "m$it",
            orgId = ORG,
            subject = "s",
            body = "",
            senderId = "other",
            senderName = null,
            isRead = true,
            mkdate = it.toLong(),
        )
    }

    private fun viewModel() =
        MessagesViewModel(repository, mockk(relaxed = true), mockk(relaxed = true), ORG, hiddenAuthors)

    @Test
    fun `the inbox is read in windows and grows on request`() = runTest {
        every { repository.getInbox(ORG, ListWindow.PAGE) } returns flowOf(messages(ListWindow.PAGE))
        every { repository.getInbox(ORG, 2 * ListWindow.PAGE) } returns flowOf(messages(ListWindow.PAGE + 1))
        val vm = viewModel()
        val collector = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue((vm.uiState.value as MessagesUiState.Loaded).hasOlder)

        vm.loadOlder()
        advanceUntilIdle()

        verify { repository.getInbox(ORG, 2 * ListWindow.PAGE) }
        assertFalse((vm.uiState.value as MessagesUiState.Loaded).hasOlder)
        collector.cancel()
    }

    @Test
    fun `a short inbox offers no older messages`() = runTest {
        every { repository.getInbox(ORG, ListWindow.PAGE) } returns flowOf(messages(3))
        val vm = viewModel()
        val collector = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val state = vm.uiState.value as MessagesUiState.Loaded
        assertFalse(state.hasOlder)
        collector.cancel()
    }

    @Test
    fun `messages of a hidden person disappear from every segment`() = runTest {
        val fromHidden = messages(1).single().copy(id = "hidden", senderId = "u-hidden", isRead = false)
        every { repository.getInbox(ORG, ListWindow.PAGE) } returns flowOf(messages(2) + fromHidden)
        val vm = viewModel()
        val collector = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertTrue((vm.uiState.value as MessagesUiState.Loaded).messages.any { it.id == "hidden" })

        hidden.value = listOf(HiddenAuthor(ORG, "u-hidden", "Person", 0))
        advanceUntilIdle()

        MessageFilter.entries.forEach { filter ->
            vm.setFilter(filter)
            advanceUntilIdle()
            assertFalse((vm.uiState.value as MessagesUiState.Loaded).messages.any { it.id == "hidden" })
        }
        collector.cancel()
    }

    @Test
    fun `hiding a sender stores the person, a message without sender stores nobody`() = runTest {
        every { repository.getInbox(ORG, ListWindow.PAGE) } returns flowOf(emptyList())
        val vm = viewModel()
        val message = messages(1).single().copy(senderId = "u-other", senderName = "Person")

        vm.hideSender(message.copy(senderId = " "))
        vm.hideSender(message.copy(senderId = null))
        advanceUntilIdle()
        coVerify(exactly = 0) { hiddenAuthors.hide(any()) }

        vm.hideSender(message)
        advanceUntilIdle()
        coVerify { hiddenAuthors.hide(match { it.authorId == "u-other" && it.name == "Person" && it.orgId == ORG }) }
    }

    private companion object {
        const val ORG = "org"
    }
}
