// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.messages

import androidx.compose.runtime.saveable.SaverScope
import de.studapp2.open.core.domain.Message
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ComposeDraftTest {

    private val original = Message(
        id = "m1",
        orgId = "org",
        subject = "Klausurplan",
        body = "",
        senderId = "u-1",
        senderName = "Prof. Dr. Ada Lovelace",
        isRead = true,
        mkdate = 0,
    )

    @Test
    fun `a reply prefixes the subject once and addresses the sender`() {
        val reply = ComposePrefill.reply(original)
        assertEquals(ComposeKind.Reply, reply.kind)
        assertEquals("Re: Klausurplan", reply.subject)
        assertEquals("u-1", reply.recipientId)
        assertEquals("Prof. Dr. Ada Lovelace", reply.recipientName)

        assertEquals("AW: Klausurplan", ComposePrefill.reply(original.copy(subject = "AW: Klausurplan")).subject)
        assertEquals("re:x", ComposePrefill.reply(original.copy(subject = " re:x ")).subject)
    }

    @Test
    fun `a forward prefixes the subject, carries the body and has no recipient`() {
        val forward = ComposePrefill.forward(original, "Der Plan ist online.")
        assertEquals(ComposeKind.Forward, forward.kind)
        assertEquals("Fwd: Klausurplan", forward.subject)
        assertEquals("Der Plan ist online.", forward.body)
        assertEquals(null, forward.recipientId)

        assertEquals("WG: Klausurplan", ComposePrefill.forward(original.copy(subject = "WG: Klausurplan"), "").subject)
    }

    @Test
    fun `sending needs a recipient, a subject and a body`() {
        val draft = ComposeDraft(ComposePrefill.reply(original))
        assertFalse(draft.canSend(sending = false))

        draft.body = "Danke"
        assertTrue(draft.canSend(sending = false))
        assertFalse(draft.canSend(sending = true))

        draft.subject = "  "
        assertFalse(draft.canSend(sending = false))
    }

    @Test
    fun `only text the user changed counts as unsaved`() {
        val draft = ComposeDraft(ComposePrefill.forward(original, "Text"))
        assertFalse(draft.hasUnsavedText)

        draft.body = "Text  "
        assertFalse(draft.hasUnsavedText)

        draft.body = "Text und mehr"
        assertTrue(draft.hasUnsavedText)
    }

    @Test
    fun `a recipient is added once and can be removed`() {
        val draft = ComposeDraft(ComposePrefill.reply(original))
        val same = draft.recipients.single()
        draft.add(same)
        assertEquals(1, draft.recipients.size)

        draft.remove(same)
        assertTrue(draft.recipients.isEmpty())
    }

    @Test
    fun `a saved draft comes back with text and recipients`() {
        val prefill = ComposePrefill.reply(original)
        val draft = ComposeDraft(prefill)
        draft.body = "Danke"
        val sender = draft.recipients.single()
        draft.remove(sender)
        draft.add(sender.copy(id = "u-2", fullName = "Grace Hopper", username = "ghopper"))

        val saver = ComposeDraft.saver(prefill)
        val saved = with(saver) { SaverScope { true }.save(draft) }!!
        val restored = saver.restore(saved)!!

        assertEquals(ComposeKind.Reply, restored.kind)
        assertEquals("Re: Klausurplan", restored.subject)
        assertEquals("Danke", restored.body)
        val recipient = restored.recipients.single()
        assertEquals(listOf("u-2", "Grace Hopper", "ghopper"), recipient.run { listOf(id, fullName, username) })
        assertTrue(restored.hasUnsavedText)
    }
}
