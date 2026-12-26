// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ContentReportTest {

    @Test
    fun `the reference names the item, not its content or author`() {
        val reference = ContentReport.reference(
            ContentReport.Item(
                ContentReport.Kind.BLUBBER_COMMENT,
                itemId = "c0ffee",
                containerId = "t1",
                createdAt = 1_700_000_000L,
            ),
        )

        assertEquals("type: blubber-comment\nid: c0ffee\nchannel: t1\ncreated: 2023-11-14T22:13:20Z", reference)
    }

    @Test
    fun `a forum posting is found by its discussion`() {
        val item = ContentReport.Item(ContentReport.Kind.FORUM_POSTING, "p1", containerId = "d1", createdAt = 0)

        assertEquals(
            "type: forum-posting\nid: p1\ndiscussion: d1\ncreated: 1970-01-01T00:00:00Z",
            ContentReport.reference(item),
        )
    }

    @Test
    fun `a whole chat is named by its own id`() {
        val reference = ContentReport.reference(ContentReport.Item(ContentReport.Kind.BLUBBER_THREAD, "t1", null, 0))

        assertEquals("type: blubber-thread\nid: t1\ncreated: 1970-01-01T00:00:00Z", reference)
    }

    @Test
    fun `a message reference has no channel line`() {
        val reference = ContentReport.reference(ContentReport.Item(ContentReport.Kind.MESSAGE, "m1", null, 0))

        assertFalse("channel" in reference)
    }

    @Test
    fun `subject and body are percent-encoded so they cannot add header fields`() {
        val uri = ContentReport.mailtoUri("support@uni.example", "Meldung & mehr", "a b\n&bcc=x@evil.example")

        assertEquals(
            "mailto:support@uni.example?subject=Meldung%20%26%20mehr&body=a%20b%0A%26bcc%3Dx%40evil.example",
            uri,
        )
        assertTrue(uri!!.indexOf('&') == uri.indexOf("&body="))
    }

    @Test
    fun `no usable support address means no report action`() {
        assertNull(ContentReport.mailtoUri(null, "s", "b"))
        assertNull(ContentReport.mailtoUri("support@uni.example?bcc=x@evil.example", "s", "b"))
    }

    @Test
    fun `without a usable institution address reports go to the app's support, which learns the site`() {
        val fallback = ContentReport.Recipient(AppAttribution.SUPPORT_EMAIL, "Uni Muster (studip.uni.example)")

        assertEquals(ContentReport.Recipient("support@uni.example"), recipientFor("support@uni.example"))
        assertEquals(fallback, recipientFor(null))
        assertEquals(fallback, recipientFor("  "))
        // An address that tries to add header fields is not used, and not passed on either.
        assertEquals(fallback, recipientFor("support@uni.example?bcc=x@evil.example"))
        assertEquals(fallback, recipientFor("a@uni.example\nBcc: x@evil.example"))
        assertEquals(ContentReport.Recipient(AppAttribution.SUPPORT_EMAIL), ContentReport.recipient(null))
    }

    private fun recipientFor(supportEmail: String?) = ContentReport.recipient(
        Organization(
            id = "studip.uni.example",
            displayName = "Uni Muster",
            shortTitle = "Muster",
            host = "studip.uni.example",
            oauth2AuthorizeUrl = "",
            oauth2TokenUrl = "",
            oauth2ClientId = "",
            oauth2RedirectUri = "",
            iconUrl = null,
            webHomeUrl = null,
            supportEmail = supportEmail,
        ),
    )

    @Test
    fun `the fallback draft carries only the reference, no content and no names`() {
        val reference = ContentReport.reference(ContentReport.Item(ContentReport.Kind.MESSAGE, "m1", null, 0))
        val uri = ContentReport.mailtoUri(ContentReport.recipient(null).address, "Meldung", reference)

        assertEquals(
            "mailto:support@studapp2.de?subject=Meldung" +
                "&body=type%3A%20message%0Aid%3A%20m1%0Acreated%3A%201970-01-01T00%3A00%3A00Z",
            uri,
        )
    }
}
