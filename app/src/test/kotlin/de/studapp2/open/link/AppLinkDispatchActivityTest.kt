// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.link

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import de.studapp2.open.MainActivity
import de.studapp2.open.core.connect.PendingConnectRequests
import net.openid.appauth.RedirectUriReceiverActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The scheme dispatcher against the merged manifest: it is the only handler of
 * the app scheme, forwards the OAuth redirect unchanged to AppAuth, parks a
 * valid connect link for the login screen and drops everything else.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AppLinkDispatchActivityTest {

    private val pending = PendingConnectRequests()
    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        startKoin { modules(module { single { pending } }) }
    }

    @After
    fun tearDown() = stopKoin()

    private fun view(link: String) = Intent(Intent.ACTION_VIEW, Uri.parse(link))
        .addCategory(Intent.CATEGORY_BROWSABLE)

    private fun dispatch(link: String): Intent? {
        val controller = Robolectric.buildActivity(AppLinkDispatchActivity::class.java, view(link)).create()
        assertTrue("dispatcher must finish right away", controller.get().isFinishing)
        return shadowOf(controller.get()).nextStartedActivity
    }

    @Test
    fun `only the dispatcher handles the app scheme`() {
        val handlers = app.packageManager.queryIntentActivities(
            view("de.studapp2.open:/oauth2/callback?code=x&state=y"),
            PackageManager.MATCH_ALL,
        ).map { it.activityInfo.name }
        assertEquals(listOf(AppLinkDispatchActivity::class.java.name), handlers)
    }

    @Test
    fun `oauth redirect is forwarded unchanged to AppAuth`() {
        val link = "de.studapp2.open:/oauth2/callback?code=abc&state=xyz"
        val forwarded = dispatch(link)!!
        assertEquals(RedirectUriReceiverActivity::class.java.name, forwarded.component?.className)
        assertEquals(Intent.ACTION_VIEW, forwarded.action)
        assertEquals(Uri.parse(link), forwarded.data)
        assertNull(pending.request.value)
    }

    @Test
    fun `valid connect link is parked and opens the app without connecting`() {
        val started = dispatch("de.studapp2.open:/connect?host=studip.example.org&p=7k2m9qx4t8wz3rbn6fj5hcdv0a")!!
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals("studip.example.org", pending.request.value?.host)
        assertEquals("7K2M9QX4T8WZ3RBN6FJ5HCDV0A", pending.request.value?.code)
    }

    @Test
    fun `a device-search link of an earlier version is dropped`() {
        assertNull(dispatch("de.studapp2.open:/item/course-c1"))
        assertNull(pending.request.value)
    }

    @Test
    fun `invalid connect link and unknown paths are dropped`() {
        assertNull(dispatch("de.studapp2.open:/connect?host=https%3A%2F%2Fevil.example.org"))
        assertNull(dispatch("de.studapp2.open:/connect?host=studip.example.org&p=too-short"))
        assertNull(dispatch("de.studapp2.open:/something"))
        assertNull(pending.request.value)
    }
}
