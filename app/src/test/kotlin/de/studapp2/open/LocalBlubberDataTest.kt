// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberDraftRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class LocalBlubberDataTest {
    private val outbox = mockk<BlubberOutboxRepository>(relaxed = true)
    private val drafts = mockk<BlubberDraftRepository>(relaxed = true)
    private val comments = mockk<BlubberCommentRepository>(relaxed = true)
    private val threads = mockk<BlubberThreadRepository>(relaxed = true)

    @Test
    fun `removing the tile leaves neither chats nor a text that was not sent`() = runTest {
        LocalBlubberData(outbox, drafts, comments, threads).delete("org")

        coVerify {
            outbox.deleteAll("org")
            drafts.save("org", null)
            comments.deleteAll("org")
            threads.deleteAll("org")
        }
    }
}
