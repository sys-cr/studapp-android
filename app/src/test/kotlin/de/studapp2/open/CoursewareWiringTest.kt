// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import de.studapp2.open.di.appModule
import de.studapp2.open.feature.courseware.CoursewareCardState
import de.studapp2.open.feature.courseware.CoursewareCardViewModel
import de.studapp2.open.feature.courseware.CoursewareViewModel
import de.studapp2.open.storage.FakeAndroidKeyStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.parameter.parametersOf
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The Courseware view models resolve with the parameters the routes pass. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class CoursewareWiringTest {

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
    fun cardWithoutTheFeatureIsHiddenAndSendsNothing() {
        val card = koin.get<CoursewareCardViewModel> { parametersOf("org", BASE, "c1", false) }
        assertEquals(CoursewareCardState.Hidden, card.state.value)
    }

    @Test
    fun readerResolvesWithAndWithoutAStartUnit() {
        assertNotNull(koin.get<CoursewareViewModel> { parametersOf("org", BASE, "c1", null) })
        assertNotNull(koin.get<CoursewareViewModel> { parametersOf("org", BASE, "c1", "1") })
    }

    private companion object {
        const val BASE = "https://studip.example.org/jsonapi.php/v1"
    }
}
