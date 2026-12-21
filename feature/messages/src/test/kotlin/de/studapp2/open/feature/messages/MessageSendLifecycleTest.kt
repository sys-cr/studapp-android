// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import de.studapp2.open.core.domain.Message
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.repository.OrganizationRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * Send lifecycle of the shared messages ViewModel: after a
 * reply, "forward" opens a composer that must not see the earlier `Sent` state
 * and close at once, dropping the forwarded text.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MessageSendLifecycleTest {

    private val repository = mockk<MessageRepository>(relaxed = true)
    private val organizations = mockk<OrganizationRepository>(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { repository.getInbox(any(), any()) } returns flowOf(emptyList())
        every { repository.getUnreadCount(any()) } returns flowOf(0)
        coEvery { repository.syncMessages(any()) } returns ME
        coEvery { organizations.getOrganizationById(any()) } returns null
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = MessagesViewModel(
        repository,
        mockk(relaxed = true),
        organizations,
        ORG,
        mockk<HiddenAuthorRepository> { every { observe(any()) } returns flowOf(emptyList()) },
    )

    /** Listens like an open screen; eager so the background collector keeps up. */
    private fun TestScope.listen(vm: MessagesViewModel): MutableList<MessageSent> {
        val heard = mutableListOf<MessageSent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.sent.collect { heard += it } }
        return heard
    }

    @Test
    fun `forwarding after a reply opens a composer that stays open`() = runTest {
        coEvery { repository.sendMessage("u-sender", "Re: Hallo", "Danke") } returns true
        val vm = viewModel()
        advanceUntilIdle()
        val detail = listen(vm)

        vm.sendReply("u-sender", "Re: Hallo", "Danke")
        advanceUntilIdle()
        assertEquals(listOf(MessageSent.Reply), detail)
        assertEquals(SendState.Idle, vm.sendState.value)

        // "Forward" opens the composer: it resets and listens from now on.
        vm.resetSend()
        val composer = listen(vm)
        advanceUntilIdle()

        assertEquals(emptyList<MessageSent>(), composer)
        assertEquals(SendState.Idle, vm.sendState.value)
    }

    @Test
    fun `a new message tells the composer, a reply only the detail`() = runTest {
        coEvery { repository.sendMessage(listOf("u1", "u2"), "Betreff", "Text") } returns true
        val vm = viewModel()
        val heard = listen(vm)

        vm.send(listOf("u1", "u2"), "Betreff", "Text")
        advanceUntilIdle()

        assertEquals(listOf(MessageSent.NewMessage), heard)
    }

    @Test
    fun `a failed send stays an error and confirms nothing`() = runTest {
        coEvery { repository.sendMessage(any<String>(), any(), any()) } returns false
        val vm = viewModel()
        val heard = listen(vm)

        vm.sendReply("u-sender", "Re: Hallo", "Danke")
        advanceUntilIdle()

        assertEquals(SendState.Error, vm.sendState.value)
        assertEquals(emptyList<MessageSent>(), heard)
    }

    @Test
    fun `the send shows progress while in flight`() = runTest {
        val gate = CompletableDeferred<Boolean>()
        coEvery { repository.sendMessage(any<List<String>>(), any(), any()) } coAnswers { gate.await() }
        val vm = viewModel()

        vm.send(listOf("u1"), "Betreff", "Text")
        advanceUntilIdle()
        assertEquals(SendState.Sending, vm.sendState.value)

        gate.complete(true)
        advanceUntilIdle()
        assertEquals(SendState.Idle, vm.sendState.value)
    }

    @Test
    fun `incomplete input is not sent`() = runTest {
        val vm = viewModel()

        vm.sendReply(null, "Re: x", "Text")
        vm.sendReply("u1", "Re: x", "   ")
        vm.send(emptyList(), "Betreff", "Text")
        advanceUntilIdle()

        coVerify(exactly = 0) { repository.sendMessage(any<String>(), any(), any()) }
        coVerify(exactly = 0) { repository.sendMessage(any<List<String>>(), any(), any()) }
    }

    @Test
    fun `a delivered message refreshes the inbox`() = runTest {
        coEvery { repository.sendMessage(any<String>(), any(), any()) } returns true
        val vm = viewModel()
        advanceUntilIdle()

        vm.sendReply("u-sender", "Re: Hallo", "Danke")
        advanceUntilIdle()

        coVerify(exactly = 2) { repository.syncMessages(ORG) }
    }

    @Test
    fun `filters split the inbox by sender and read state`() = runTest {
        val mine = message("m1", senderId = ME, isRead = true)
        val unread = message("m2", senderId = "other", isRead = false)
        val read = message("m3", senderId = "other", isRead = true)
        every { repository.getInbox(ORG, any()) } returns flowOf(listOf(mine, unread, read))
        every { repository.getUnreadCount(ORG) } returns flowOf(1)
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        fun shown() = (vm.uiState.value as MessagesUiState.Loaded).messages.map { it.id }
        assertEquals(listOf("m2"), shown())
        vm.setFilter(MessageFilter.Inbox)
        advanceUntilIdle()
        assertEquals(listOf("m2", "m3"), shown())
        vm.setFilter(MessageFilter.Sent)
        advanceUntilIdle()
        assertEquals(listOf("m1"), shown())
    }

    @Test
    fun `a clean inbox opens on all messages instead of an empty unread list`() = runTest {
        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(MessageFilter.Inbox, vm.filter.value)
    }

    @Test
    fun `an organisation without messaging shows unsupported and does not sync`() = runTest {
        coEvery { organizations.getOrganizationById(ORG) } returns mockk<Organization>(relaxed = true) {
            every { features } returns setOf("blubber")
        }
        val vm = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(MessagesUiState.Unsupported, vm.uiState.value)
        coVerify(exactly = 0) { repository.syncMessages(any()) }
    }

    @Test
    fun `bulk mark-as-read reports progress and ends idle`() = runTest {
        val vm = viewModel()
        val seen = mutableListOf<BulkProgress?>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.bulkProgress.collect { seen += it } }

        vm.markSelectedRead((1..6).map { "m$it" })
        advanceUntilIdle()

        coVerify(exactly = 6) { repository.markRead(any(), ORG) }
        assertEquals(BulkProgress(6, 6), seen.filterNotNull().last())
        assertEquals(null, vm.bulkProgress.value)
    }

    private fun message(id: String, senderId: String, isRead: Boolean) = Message(
        id = id,
        orgId = ORG,
        subject = "s",
        body = "",
        senderId = senderId,
        senderName = null,
        isRead = isRead,
        mkdate = 0,
    )

    private companion object {
        const val ORG = "org"
        const val ME = "u-me"
    }
}
