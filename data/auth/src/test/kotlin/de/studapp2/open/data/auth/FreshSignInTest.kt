// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.content.Context
import android.content.SharedPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FreshSignInTest {
    private val values = mutableMapOf<String, Boolean>()
    private val context = mockk<Context> {
        every { getSharedPreferences(any(), any()) } returns prefs()
        every { getSharedPreferences(SessionEndSignals.FILE, any()) } returns InMemoryPreferences()
    }

    @Test
    fun `sign-out asks for a fresh sign-in and a new session lifts it`() = runTest {
        val storage = mockk<TokenStorage>(relaxed = true)
        coEvery { storage.clearTokens(any()) } returns Unit
        val service = AuthService(context, storage)
        val flag = FreshSignIn(context)

        service.clearSession("org")
        assertTrue(flag.isRequired())

        service.storeNewSession {}
        assertFalse(flag.isRequired())
    }

    /** SharedPreferences backed by [values], enough for a boolean flag. */
    private fun prefs(): SharedPreferences {
        val editor = mockk<SharedPreferences.Editor>()
        val key = slot<String>()
        val value = slot<Boolean>()
        every { editor.putBoolean(capture(key), capture(value)) } answers {
            values[key.captured] = value.captured
            editor
        }
        every { editor.remove(capture(key)) } answers {
            values.remove(key.captured)
            editor
        }
        every { editor.apply() } returns Unit
        return mockk {
            every { getBoolean(any(), any()) } answers { values[firstArg()] ?: secondArg() }
            every { edit() } returns editor
        }
    }
}
