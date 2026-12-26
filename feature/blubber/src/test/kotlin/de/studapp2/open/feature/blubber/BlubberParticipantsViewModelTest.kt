// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.blubber

import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlubberParticipantsViewModelTest {
    private val users = mockk<UserRepository>(relaxed = true)
    private val conversations = mockk<BlubberConversationService>(relaxed = true)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `typing sends one search for the final term`() = runTest {
        val viewModel = viewModel()

        viewModel.search("Mül")
        viewModel.search("Müll")
        viewModel.search("Müller")
        advanceUntilIdle()

        coVerify(exactly = 1) { users.searchUsers(any(), ORG) }
        coVerify(exactly = 1) { users.searchUsers("Müller", ORG) }
    }

    @Test
    fun `a slow answer for an older term cannot overwrite the newer one`() = runTest {
        coEvery { users.searchUsers("Müll", ORG) } coAnswers {
            delay(5_000)
            listOf(person("old"))
        }
        coEvery { users.searchUsers("Müller", ORG) } returns listOf(person("new"))
        val viewModel = viewModel()

        viewModel.search("Müll")
        testScheduler.advanceTimeBy(1_000)
        viewModel.search("Müller")
        advanceUntilIdle()

        assertEquals(listOf("new"), viewModel.candidates.value.map { it.id })
    }

    @Test
    fun `participants that could not be read are told and can be read again`() = runTest {
        coEvery { conversations.participants("t1", ORG) } throws java.io.IOException("offline")
        val viewModel = viewModel()
        viewModel.load()
        advanceUntilIdle()
        assertEquals(true, viewModel.state.value.loadFailed)

        coEvery { conversations.participants("t1", ORG) } returns listOf(person("in"))
        viewModel.load()
        advanceUntilIdle()
        assertEquals(false, viewModel.state.value.loadFailed)
    }

    @Test
    fun `people already in the chat are not offered for inviting`() = runTest {
        coEvery { conversations.participants("t1", ORG) } returns listOf(person("in"))
        coEvery { users.searchUsers("Müller", ORG) } returns listOf(person("in"), person("out"))
        val viewModel = viewModel()
        viewModel.load()
        advanceUntilIdle()

        viewModel.search("Müller")
        advanceUntilIdle()

        assertEquals(listOf("out"), viewModel.candidates.value.map { it.id })
    }

    @Test
    fun `a refused invitation is reported until acknowledged`() = runTest {
        coEvery { conversations.addParticipants(any(), any()) } throws IllegalStateException("403")
        val viewModel = viewModel()

        viewModel.invite(person("out"))
        advanceUntilIdle()
        assertEquals(true, viewModel.state.value.failed)

        viewModel.acknowledgeFailure()
        assertEquals(false, viewModel.state.value.failed)
    }

    @Test
    fun `nobody leaves a chat before it is known who is reading`() = runTest {
        coEvery { users.storedProfile(ORG) } returns null
        coEvery { users.fetchProfile(ORG, any()) } returns null
        val viewModel = viewModel()
        viewModel.load()
        advanceUntilIdle()

        viewModel.leave()
        advanceUntilIdle()

        coVerify(exactly = 0) { conversations.leave(any(), any(), any()) }
    }

    @Test
    fun `a second tap neither leaves nor invites twice`() = runTest {
        coEvery { users.storedProfile(ORG) } returns person("me")
        val viewModel = viewModel()
        viewModel.load()
        advanceUntilIdle()

        viewModel.invite(person("out"))
        viewModel.invite(person("out"))
        advanceUntilIdle()
        viewModel.leave()
        viewModel.leave()
        advanceUntilIdle()

        coVerify(exactly = 1) { conversations.addParticipants(listOf("out"), "t1") }
        coVerify(exactly = 1) { conversations.leave("t1", ORG, "me") }
    }

    @Test
    fun `reading the people again keeps what happened meanwhile`() = runTest {
        coEvery { users.storedProfile(ORG) } returns person("me")
        coEvery { conversations.participants("t1", ORG) } coAnswers {
            delay(5_000)
            listOf(person("me"))
        }
        val viewModel = viewModel()
        viewModel.load()
        advanceUntilIdle()
        viewModel.load()
        viewModel.leave()
        advanceUntilIdle()

        assertEquals(true, viewModel.state.value.left)
    }

    private fun viewModel() = BlubberParticipantsViewModel(
        conversationService = conversations,
        userRepository = users,
        orgId = ORG,
        threadId = "t1",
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
