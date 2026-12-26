// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import de.studapp2.open.core.domain.blubber.BlubberChatCreation
import de.studapp2.open.core.domain.blubber.BlubberChatPerson
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files

/**
 * The device choices of the settings pages are written to and read back from
 * the preferences file. The store is one per process, so every value set here
 * differs from its default.
 */
class DataStoreAppPreferencesTest {

    private val prefs = DataStoreAppPreferences(context, mockk(relaxed = true))

    @Test
    fun `the colour scheme is stored`() = runTest {
        prefs.setColorSchemeId("forest")

        assertEquals("forest", prefs.colorSchemeId.first())
    }

    @Test
    fun `the reminder switch and lead time are stored`() = runTest {
        prefs.setSessionRemindersEnabled(true)
        prefs.setSessionReminderLeadMinutes(60)

        assertTrue(prefs.sessionRemindersEnabled.first())
        assertEquals(60, prefs.sessionReminderLeadMinutes.first())
    }

    @Test
    fun `the favourite canteen can be taken back`() = runTest {
        prefs.setFavoriteMensaId("org", 7)
        assertEquals(7, prefs.favoriteMensaId("org").first())

        prefs.setFavoriteMensaId("org", null)
        assertEquals(null, prefs.favoriteMensaId("org").first())
    }

    @Test
    fun `an unfinished chat is kept per organisation and goes at sign-out`() = runTest {
        val drafts = DataStoreBlubberDraftRepository(context)
        val draft = BlubberPrivateChatDraft(
            participants = listOf(BlubberChatPerson("u2", "Lena Testfeld")),
            message = "Hallo, \"du\"",
            creation = BlubberChatCreation("Hallo", setOf("t1")),
        )
        drafts.save("org", draft)

        assertEquals(draft, drafts.load("org"))
        assertNull(drafts.load("other"))

        prefs.clearAccountScoped()
        assertNull(drafts.load("org"))
    }

    @Test
    fun `whoever shows the iCal key sees it go at sign-out`() = runTest {
        var stored: String? = "abcd1234"
        val store = object : IcalKeyStore {
            override fun get(orgId: String) = stored
            override fun put(orgId: String, key: String) = Unit
            override fun clear() {
                stored = null
            }
        }
        val prefs = DataStoreAppPreferences(context, store)
        val seen = Channel<String?>(Channel.UNLIMITED)
        val watcher = launch { prefs.icalKey("org").collect(seen::send) }
        assertEquals("abcd1234", seen.receive())

        prefs.clearAccountScoped()

        assertNull(seen.receive())
        watcher.cancel()
    }

    @Test
    fun `an update changes the unfinished chat but brings no removed one back`() = runTest {
        val drafts = DataStoreBlubberDraftRepository(context)
        val draft = BlubberPrivateChatDraft(participants = emptyList(), message = "Hallo")
        drafts.save("update", draft)

        drafts.update("update", draft.copy(threadId = "t1"))
        assertEquals("t1", drafts.load("update")?.threadId)

        drafts.save("update", null)
        drafts.update("update", draft)
        assertNull(drafts.load("update"))
    }

    private companion object {
        // A Context that only hands out a private files directory, which is
        // all the preferences DataStore asks of it.
        val context: Context = run {
            val files = Files.createTempDirectory("app-prefs").toFile().apply { deleteOnExit() }
            mockk<Context>().also { context ->
                every { context.filesDir } returns files
                every { context.applicationContext } returns context
            }
        }
    }
}
