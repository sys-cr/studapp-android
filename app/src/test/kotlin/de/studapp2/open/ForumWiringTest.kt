// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.di.appModule
import de.studapp2.open.feature.forum.ForumListContent
import de.studapp2.open.feature.forum.ForumListViewModel
import de.studapp2.open.feature.forum.ForumOverviewContent
import de.studapp2.open.feature.forum.ForumOverviewViewModel
import de.studapp2.open.feature.forum.ForumThreadContent
import de.studapp2.open.feature.forum.ForumThreadViewModel
import de.studapp2.open.storage.FakeAndroidKeyStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The forum's view models resolve with the parameters the route passes. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ForumWiringTest {

    private val koin = run {
        FakeAndroidKeyStore.install()
        startKoin {
            androidContext(RuntimeEnvironment.getApplication())
            modules(appModule)
        }.koin
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun listAndThreadResolve() {
        val list = koin.get<ForumListViewModel> { parametersOf("org", BASE, "c1") }
        assertEquals(ForumListContent.Loading, list.state.value.content)
        val thread = koin.get<ForumThreadViewModel> { parametersOf("org", BASE, "c1", "d1") }
        assertEquals(ForumThreadContent.Loading, thread.state.value.content)
        val overview = koin.get<ForumOverviewViewModel> { parametersOf("org", BASE) }
        assertEquals(ForumOverviewContent.Loading, overview.state.value.content)
    }

    @Test
    fun theTileIsThereOnlyWhereTheSiteSwitchedTheForumOn() {
        val site = Organization(
            id = "org",
            displayName = "Uni",
            shortTitle = "Uni",
            host = "studip.example.org",
            oauth2AuthorizeUrl = "",
            oauth2TokenUrl = "",
            oauth2ClientId = "",
            oauth2RedirectUri = "",
            iconUrl = null,
            webHomeUrl = null,
            features = setOf("forum"),
        )
        assertTrue(isForumAvailable(site))
        assertFalse(isForumAvailable(site.copy(features = setOf("courses"))))
        assertFalse(isForumAvailable(null))
        assertEquals("dispatch.php/course/forum/index?cid=c1", forumWebPathOf(site.copy(studipVersion = "6.0.3"), "c1"))
        assertNull(forumWebPathOf(site.copy(studipVersion = "6.1"), "c1"))
        assertNull(forumWebPathOf(site, "c1"))
        assertTrue(isForumOverviewAvailable(site))
        assertFalse(isForumOverviewAvailable(site.copy(studipVersion = "6.0.3")))
        assertFalse(isForumOverviewAvailable(site.copy(features = setOf("courses"))))
    }

    private companion object {
        const val BASE = "https://studip.example.org/jsonapi.php/v1"
    }
}
