// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.data.net.tlsFloorSocketFactory
import de.studapp2.open.di.appModule
import de.studapp2.open.feature.files.clearInterruptedDownloads
import de.studapp2.open.files.followDocumentRoots
import de.studapp2.open.news.NewsSyncScheduler
import de.studapp2.open.ui.components.blubber.installHardenedImageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

/** Application entry point – initialises Koin DI. */
class StudApp2Application : Application() {
    /** Lives as long as the process: the app language follows the profile, the file browser the session. */
    private val processScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Chat pictures go through the same transport rules as every other
        // request: no redirects to other hosts, https only, TLS 1.2+.
        installHardenedImageLoader(this, tlsFloorSocketFactory)
        startKoin {
            androidLogger(if (BuildConfig.DEBUG) Level.ERROR else Level.NONE)
            androidContext(this@StudApp2Application)
            modules(appModule)
        }
        // Periodic background news-notification poll. Self-gating on
        // session + prefs, so safe to schedule unconditionally.
        NewsSyncScheduler.schedule(this)
        // The search index of earlier versions held titles nothing read; it goes.
        processScope.launch(Dispatchers.IO) { RetiredSearchIndex.delete(this@StudApp2Application) }
        val startedAt = System.currentTimeMillis()
        processScope.launch(Dispatchers.IO) { clearInterruptedDownloads(this@StudApp2Application, startedAt) }
        // Applies the Stud.IP profile language while the person follows it.
        val follower = AppLanguageFollower(get<AppPreferences>(), PlatformAppLocales(this))
        processScope.launch { follower.run() }
        val session = get<SessionStateRepository>().observeSession()
        processScope.launch { followDocumentRoots(this@StudApp2Application, session) }
    }
}
