// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import de.studapp2.open.core.domain.AppAttribution
import de.studapp2.open.core.domain.HiddenAuthor
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.domain.forum.ForumPosting
import de.studapp2.open.core.domain.forum.ForumQuote
import de.studapp2.open.core.domain.forum.ForumReaction
import de.studapp2.open.core.domain.forum.ForumReactionTally
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.sync.forum.ForumReplyResult
import de.studapp2.open.data.sync.forum.ForumSyncResult
import de.studapp2.open.data.sync.forum.ForumSyncService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForumThreadViewModelTest {

    private val syncService = mockk<ForumSyncService>()
    private val discussions = mockk<ForumDiscussionRepository>()
    private val postings = mockk<ForumPostingRepository>()
    private val hiddenAuthors = mockk<HiddenAuthorRepository>(relaxUnitFun = true)
    private val organizations = mockk<OrganizationRepository>()
    private val users = mockk<UserRepository>()
    private val viewModel by lazy {
        ForumThreadViewModel(
            syncService,
            ForumStores(discussions, postings),
            hiddenAuthors,
            organizations,
            users,
            ORG,
            COURSE,
            THREAD,
        )
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { organizations.getOrganizationById(ORG) } returns null
        coEvery { users.storedProfile(ORG) } returns profile()
        coEvery { hiddenAuthors.all(ORG) } returns emptyList()
        coEvery { discussions.find(THREAD, ORG) } returns discussion()
        coEvery { syncService.syncPostings(THREAD, COURSE, ORG) } returns ForumSyncResult.Synced
        given(posting("p1"), posting("p2", authorId = ME, authorName = "Ich"))
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `only other people's postings can be hidden, and reports have an address`() {
        viewModel.load()

        assertEquals(listOf(false, true), items().map { it.isOwn })
        assertEquals(listOf(true, false), items().map { it.canHide })
        assertEquals(AppAttribution.SUPPORT_EMAIL, viewModel.state.value.reportTo?.address)
        assertTrue(viewModel.state.value.canReply)
        viewModel.hideAuthor(items().last().posting)
        coVerify(exactly = 0) { hiddenAuthors.hide(any()) }
    }

    @Test
    fun `a hidden person disappears with their postings and reactions`() {
        given(
            posting("p1"),
            posting("p2", authorId = ME).copy(
                reactions = listOf(ForumReaction("1", "👍", "u1"), ForumReaction("2", "🚀", ME)),
            ),
        )
        viewModel.load()
        coEvery { hiddenAuthors.all(ORG) } returns listOf(HiddenAuthor(ORG, "u1", "Kim Beispiel", 1))
        viewModel.startQuote(items().first().posting, ANONYMOUS, UNKNOWN)

        viewModel.hideAuthor(items().first().posting)

        coVerify { hiddenAuthors.hide(match { it.authorId == "u1" && it.name == "Kim Beispiel" && it.orgId == ORG }) }
        assertEquals(listOf("p2"), items().map { it.posting.id })
        assertEquals(listOf(ForumReactionTally("🚀", 1, isMine = true)), items().single().tallies)
        assertNull(viewModel.state.value.quote)

        given(posting("p1"))
        viewModel.load()
        assertEquals(ForumThreadEmpty.OnlyHidden, content().empty)
    }

    @Test
    fun `an anonymous posting is quoted without a name and offers no hiding, also the own one`() {
        val own = posting("p1", authorId = ME, authorName = "Ich").copy(isAnonymous = true)
        given(own, posting("p2", authorId = null, authorName = null).copy(isAnonymous = true))
        viewModel.load()

        items().forEach { item ->
            assertFalse(item.canHide)
            viewModel.startQuote(item.posting, ANONYMOUS, UNKNOWN)
            assertEquals(ANONYMOUS, viewModel.state.value.quote?.author)
        }
        viewModel.startQuote(posting("p3", authorName = null), ANONYMOUS, UNKNOWN)
        assertEquals(ForumQuote("p3", UNKNOWN, "Text p3"), viewModel.state.value.quote)
        viewModel.clearQuote()
        assertNull(viewModel.state.value.quote)
    }

    @Test
    fun `a sent reply stays sent when reading afterwards fails`() {
        viewModel.load()
        replyAnswers(ForumReplyResult.Sent)
        coEvery { syncService.syncPostings(THREAD, COURSE, ORG) } returns ForumSyncResult.Failed
        given(posting("p1"), posting("p3", authorId = ME))
        viewModel.startQuote(posting("p1"), ANONYMOUS, UNKNOWN)
        viewModel.onDraftChange("Antwort")

        viewModel.send()

        assertEquals("", viewModel.draft.value)
        assertNull(viewModel.state.value.notice)
        assertNull(viewModel.state.value.quote)
        assertEquals(listOf("p1", "p3"), items().map { it.posting.id })
        coVerify { syncService.reply("Antwort", ForumQuote("p1", "Kim Beispiel", "Text p1"), THREAD, COURSE, ORG) }
    }

    @Test
    fun `a reply that failed or stays open keeps text and quotation`() {
        viewModel.load()
        viewModel.startQuote(posting("p1"), ANONYMOUS, UNKNOWN)
        viewModel.onDraftChange("Antwort")
        mapOf(
            ForumReplyResult.Failed to ForumNotice.ReplyFailed,
            ForumReplyResult.Unconfirmed to ForumNotice.ReplyUnconfirmed,
            ForumReplyResult.EarlierArrived to ForumNotice.EarlierReplyArrived,
        ).forEach { (result, notice) ->
            replyAnswers(result)
            viewModel.send()
            assertEquals(notice, viewModel.state.value.notice)
            assertEquals("Antwort", viewModel.draft.value)
            assertEquals("p1", viewModel.state.value.quote?.postingId)
            assertFalse(viewModel.state.value.isSending)
            viewModel.acknowledgeNotice()
            assertNull(viewModel.state.value.notice)
        }
    }

    @Test
    fun `text typed while a reply is on its way stays, and nothing is sent twice`() {
        viewModel.load()
        val answer = CompletableDeferred<ForumReplyResult>()
        coEvery { syncService.reply(any(), any(), any(), any(), any()) } coAnswers { answer.await() }
        viewModel.onDraftChange("Eins")
        viewModel.send()
        viewModel.send()
        assertTrue(viewModel.state.value.isSending)
        viewModel.onDraftChange("Eins\nZwei")
        viewModel.startQuote(posting("p2"), ANONYMOUS, UNKNOWN)

        answer.complete(ForumReplyResult.Sent)

        assertEquals("Zwei", viewModel.draft.value)
        assertEquals("p2", viewModel.state.value.quote?.postingId)
        coVerify(exactly = 1) { syncService.reply(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a closed thread says so and takes no reply`() {
        coEvery { discussions.find(THREAD, ORG) } returns discussion().copy(isClosed = true)
        given()
        viewModel.load()
        viewModel.onDraftChange("Antwort")
        viewModel.send()

        assertTrue(viewModel.state.value.isClosed)
        assertFalse(viewModel.state.value.canReply)
        assertEquals(ForumThreadEmpty.Closed, content().empty)
        coVerify(exactly = 0) { syncService.reply(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `losing access replaces the stored postings with the website, keeping the draft`() {
        viewModel.load()
        viewModel.onDraftChange("Angefangen")
        listOf(ForumSyncResult.Denied, ForumSyncResult.Missing).forEach { result ->
            coEvery { syncService.syncPostings(THREAD, COURSE, ORG) } returns result
            viewModel.load()
            assertEquals(ForumThreadContent.WebFallback, viewModel.state.value.content)
            assertFalse(viewModel.state.value.canReply)
            assertEquals("Angefangen", viewModel.draft.value)
        }
    }

    @Test
    fun `without an answer stored postings stay, and without any there is an error`() {
        coEvery { syncService.syncPostings(THREAD, COURSE, ORG) } returns ForumSyncResult.Failed
        viewModel.load()
        assertTrue(content().isStale)

        given()
        viewModel.load()
        assertEquals(ForumThreadContent.Error, viewModel.state.value.content)
    }

    @Test
    fun `a thread that is not stored is looked up first, and the person asked for if unknown`() {
        coEvery { users.storedProfile(ORG) } returns null
        coEvery { syncService.currentUserId() } returns ME
        coEvery { discussions.find(THREAD, ORG) } returns null
        coEvery { syncService.syncDiscussions(COURSE, ORG) } coAnswers {
            coEvery { discussions.find(THREAD, ORG) } returns discussion()
            ForumSyncResult.Synced
        }

        viewModel.load()

        assertEquals("Thema $THREAD", viewModel.state.value.title)
        assertEquals(listOf(false, true), items().map { it.isOwn })
    }

    @Test
    fun `a failed reaction is reported, a placed one read back`() {
        viewModel.load()
        coEvery { syncService.toggleReaction(any(), "👍") } returns false
        viewModel.toggleReaction(posting("p1"), "👍")
        assertEquals(ForumNotice.ReactionFailed, viewModel.state.value.notice)
        coVerify(exactly = 1) { syncService.syncPostings(THREAD, COURSE, ORG) }

        coEvery { syncService.toggleReaction(any(), "👍") } returns true
        viewModel.toggleReaction(posting("p1"), "👍")
        coVerify(exactly = 2) { syncService.syncPostings(THREAD, COURSE, ORG) }
    }

    @Test
    fun `stored postings show while the server is asked, and a second load waits`() {
        val answer = CompletableDeferred<ForumSyncResult>()
        coEvery { syncService.syncPostings(THREAD, COURSE, ORG) } coAnswers { answer.await() }

        viewModel.load()
        viewModel.load()

        assertEquals(listOf("p1", "p2"), items().map { it.posting.id })
        assertTrue(viewModel.state.value.isRefreshing)
        answer.complete(ForumSyncResult.Synced)
        assertFalse(viewModel.state.value.isRefreshing)
        coVerify(exactly = 1) { syncService.syncPostings(THREAD, COURSE, ORG) }
    }

    @Test
    fun `nothing stored shows loading until the server answers`() {
        given()
        val answer = CompletableDeferred<ForumSyncResult>()
        coEvery { syncService.syncPostings(THREAD, COURSE, ORG) } coAnswers { answer.await() }

        viewModel.load()

        assertEquals(ForumThreadContent.Loading, viewModel.state.value.content)
        answer.complete(ForumSyncResult.Synced)
        assertEquals(ForumThreadEmpty.NoPostings, content().empty)
    }

    @Test
    fun `reports go to the site's support address when it names one`() {
        coEvery { organizations.getOrganizationById(ORG) } returns mockk {
            every { supportEmail } returns "hilfe@uni.example"
        }
        viewModel.load()
        assertEquals("hilfe@uni.example", viewModel.state.value.reportTo?.address)
    }

    @Test
    fun `an empty draft is not sent`() {
        viewModel.load()
        viewModel.onDraftChange("   ")
        viewModel.send()
        coVerify(exactly = 0) { syncService.reply(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a second reaction waits for the first`() {
        viewModel.load()
        val answer = CompletableDeferred<Boolean>()
        coEvery { syncService.toggleReaction(any(), any()) } coAnswers { answer.await() }

        viewModel.toggleReaction(posting("p1"), "👍")
        viewModel.toggleReaction(posting("p1"), "🚀")
        answer.complete(true)

        coVerify(exactly = 1) { syncService.toggleReaction(any(), any()) }
    }

    @Test
    fun `hiding a person without a name keeps the quotation of someone else`() {
        given(posting("p1", authorName = null), posting("p3", authorId = "u3", authorName = "Alex"))
        viewModel.load()
        viewModel.startQuote(items().last().posting, ANONYMOUS, UNKNOWN)

        viewModel.hideAuthor(items().first().posting)

        coVerify { hiddenAuthors.hide(match { it.authorId == "u1" && it.name == "" }) }
        assertEquals("p3", viewModel.state.value.quote?.postingId)
    }

    @Test
    fun `hiding without a quotation leaves none, and a missing thread reads as empty`() {
        given(posting("p1"))
        coEvery { discussions.find(THREAD, ORG) } returns null
        coEvery { syncService.syncDiscussions(COURSE, ORG) } returns ForumSyncResult.Synced
        viewModel.load()
        assertEquals("", viewModel.state.value.title)
        assertFalse(viewModel.state.value.canReply)

        viewModel.hideAuthor(items().single().posting)
        given()
        viewModel.load()

        assertNull(viewModel.state.value.quote)
        assertEquals(ForumThreadEmpty.NoPostings, content().empty)
    }

    private fun given(vararg stored: ForumPosting) {
        coEvery { postings.ofDiscussion(THREAD, ORG) } returns stored.toList()
    }

    private fun replyAnswers(result: ForumReplyResult) {
        coEvery { syncService.reply(any(), any(), any(), any(), any()) } returns result
    }

    private fun content() = viewModel.state.value.content as ForumThreadContent.Postings

    private fun items() = content().items

    private fun profile() = UserProfile(
        id = ME,
        username = "ich",
        fullName = "Ich",
        firstName = "",
        lastName = "",
        email = null,
        avatarUrl = null,
        roles = emptySet(),
        orgId = ORG,
    )

    private companion object {
        const val ME = "me"
        const val ANONYMOUS = "Anonym"
        const val UNKNOWN = "Unbekannt"
    }
}
