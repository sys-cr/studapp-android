// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.repository.AppPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The app language follows the Stud.IP profile only while the switch is on. */
@OptIn(ExperimentalCoroutinesApi::class)
class AppLanguageFollowerTest {

    private val following = MutableStateFlow(false)
    private val profileLanguage = MutableStateFlow<String?>(null)
    private val preferences = mockk<AppPreferences> {
        every { followStudIpLanguage } returns following
        every { studIpLanguage } returns profileLanguage
        coEvery { setFollowStudIpLanguage(any()) } answers { following.value = firstArg() }
        coEvery { setStudIpLanguage(any()) } answers { profileLanguage.value = firstArg() }
    }

    /** Records every change, like the platform it stands in for. */
    private class RecordingLocales(override var current: String? = null) : AppLocales {
        val changes = mutableListOf<String?>()
        override fun set(tag: String?) {
            changes += tag
            current = tag
        }
    }

    private val locales = RecordingLocales()
    private val follower = AppLanguageFollower(preferences, locales)

    private fun TestScope.running() = backgroundScope.launch { follower.run() }.also { runCurrent() }

    @Test
    fun `while following, the stored profile language is applied and updated`() = runTest {
        profileLanguage.value = "en"
        running()

        follower.setFollowing(true)
        runCurrent()
        assertEquals("en", locales.current)

        profileLanguage.value = "de"
        runCurrent()
        assertEquals("de", locales.current)
    }

    @Test
    fun `turning following off clears the override`() = runTest {
        profileLanguage.value = "en"
        following.value = true
        running()
        assertEquals("en", locales.current)

        follower.setFollowing(false)
        runCurrent()

        assertFalse(following.value)
        assertNull(locales.current)
        assertEquals(listOf("en", null), locales.changes)
    }

    @Test
    fun `nothing is applied while the switch is off or no language is stored`() = runTest {
        running()
        profileLanguage.value = "en"
        runCurrent()
        assertEquals(emptyList<String?>(), locales.changes)

        profileLanguage.value = null
        following.value = true
        runCurrent()
        assertEquals(emptyList<String?>(), locales.changes)
    }

    @Test
    fun `a language picked by hand stops following and stays`() = runTest {
        profileLanguage.value = "en"
        following.value = true
        running()

        follower.select("de")
        runCurrent()
        profileLanguage.value = "en"
        runCurrent()

        assertFalse(following.value)
        assertEquals("de", locales.current)
    }
}
