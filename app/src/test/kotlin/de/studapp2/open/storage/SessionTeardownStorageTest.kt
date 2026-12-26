// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.storage

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.work.Configuration
import androidx.work.WorkManager
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import de.studapp2.open.SessionTeardown
import de.studapp2.open.core.domain.SessionReminder
import de.studapp2.open.core.domain.SessionReminderLeadTime
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.domain.ThemePreference
import de.studapp2.open.core.domain.blubber.BlubberChatPerson
import de.studapp2.open.core.domain.blubber.BlubberPrivateChatDraft
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.BlubberDraftRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.data.auth.EncryptedIcalKeyStore
import de.studapp2.open.data.auth.IcalKeyStore
import de.studapp2.open.data.auth.TokenStorage
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.di.appModule
import de.studapp2.open.feature.files.FILES_OPEN_CACHE_DIR
import de.studapp2.open.feature.files.SCAN_CACHE_DIR
import de.studapp2.open.news.NewsNotifier
import de.studapp2.open.reminders.SessionReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/**
 * Sign-out over the app's real storage: every [Retention.WIPED] location of
 * [StorageInventory] is filled with data carrying [MARKER], the teardown the
 * app wires in Koin runs, and afterwards neither the stores nor any file in
 * the app's data directory may still hold it.
 *
 * Checking only the list of steps the teardown is given, or a few directory
 * names, cannot notice a location nobody listed, or a wipe that deletes rows
 * but leaves them in the database file.
 *
 * Not covered here: the home widgets (launcher state, redrawn by the
 * teardown).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SessionTeardownStorageTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private lateinit var koin: Koin

    @Before
    fun setUp() {
        FakeAndroidKeyStore.install()
        initWorkManager(context)
        koin = startKoin {
            allowOverride(true)
            androidContext(context)
            modules(appModule)
        }.koin
    }

    @After
    fun tearDown() {
        koin.get<AppDatabase>().close()
        stopKoin()
    }

    @Test
    fun `sign-out leaves no account data in any storage location`() = runBlocking {
        val seededTables = seedDatabase(koin.get<AppDatabase>().openHelper.writableDatabase)
        seedTokens()
        koin.get<IcalKeyStore>().put(ORG, "ical-$MARKER")
        seedPreferences()
        seedSessionSignal()
        seedCacheFiles()
        seedImageCache()
        seedRetiredSearchIndex()
        seedNotification()
        seedReminder()
        assertTrue("nothing seeded", seededTables.isNotEmpty())
        assertTrue("forum not seeded", seededTables.containsAll(listOf("forum_discussions", "forum_postings")))
        assertTrue("the seed never reached the disk", filesContainingMarker().isNotEmpty())

        val failed = koin.get<SessionTeardown>().run(ORG)

        assertEquals("teardown steps failed", emptyList<String>(), failed)
        assertDatabaseEmpty(koin.get<AppDatabase>().openHelper.writableDatabase, seededTables)
        assertTokensGone()
        assertNull("iCal key survived", EncryptedIcalKeyStore(context).get(ORG))
        assertPreferencesCleared()
        assertTrue("notifications survived", notificationManager().activeNotifications.isEmpty())
        // The catch-all: whatever a store's API says, no file may still hold the data.
        assertEquals("files still holding account data", emptyList<String>(), filesContainingMarker())
    }

    @Test
    fun `a confirmed notice outlives the sign-out and goes with all local data`() = runBlocking {
        val prefs = koin.get<AppPreferences>()
        listOf(ORG, OTHER_ORG).forEach { prefs.setConfirmedDisclaimerVersion(it, "v1") }

        assertEquals(emptyList<String>(), koin.get<SessionTeardown>().run(ORG))
        assertEquals("v1", prefs.confirmedDisclaimerVersion(ORG).first())

        assertEquals(emptyList<String>(), koin.get<SessionTeardown>().run(ORG, eraseAll = true))
        listOf(ORG, OTHER_ORG).forEach { assertNull(prefs.confirmedDisclaimerVersion(it).first()) }
    }

    // MARK: seeding

    /** One row in every table, whatever tables the schema has by now. */
    private fun seedDatabase(db: SupportSQLiteDatabase): List<String> {
        val tables = userTables(db)
        tables.forEach { table ->
            val columns = db.query("PRAGMA table_info(`$table`)").use { cursor ->
                buildList {
                    while (cursor.moveToNext()) add(cursor.getString(1) to cursor.getString(2).uppercase())
                }
            }
            val values = columns.joinToString { (_, type) -> sqlValue(type) }
            db.execSQL("INSERT INTO `$table` (${columns.joinToString { "`${it.first}`" }}) VALUES ($values)")
        }
        return tables
    }

    private fun sqlValue(type: String): String = when {
        type.contains("INT") -> "1"
        type.contains("REAL") || type.contains("FLOA") || type.contains("DOUB") -> "1.0"
        type.contains("BLOB") -> "X'00'"
        else -> "'$MARKER'"
    }

    private suspend fun seedTokens() {
        koin.get<TokenStorage>().saveTokens(ORG, "access-$MARKER", "refresh-$MARKER", null)
        // An org signed in to in an earlier process: only its file knows it.
        TokenStorage(context).saveTokens(OTHER_ORG, "access-$MARKER", "refresh-$MARKER", null)
    }

    private suspend fun seedPreferences() {
        koin.get<SessionStateRepository>().save(
            SessionState(
                orgId = ORG,
                subClaim = null,
                loggedInAt = 1,
                lastForegroundAt = 1,
                jsonApiBaseUrl = "https://studip.test/jsonapi.php/v1",
                orgDisplayName = "Uni $MARKER",
            ),
        )
        val prefs = koin.get<AppPreferences>()
        prefs.setPinnedCourseIds(listOf("pin-$MARKER"))
        prefs.setFavoriteMensaId(ORG, FAVORITE_CANTEEN)
        prefs.setLastActivityPoll(LAST_POLL)
        koin.get<BlubberDraftRepository>().save(
            ORG,
            BlubberPrivateChatDraft(participants = listOf(BlubberChatPerson("u", MARKER)), message = MARKER),
        )
        // A device choice: must survive sign-out.
        prefs.setTheme(ThemePreference.Dark)
    }

    /** A session end raised in the background that no screen has taken yet. */
    private fun seedSessionSignal() {
        context.getSharedPreferences("studapp_session_signals", Context.MODE_PRIVATE)
            .edit().putString("revoked", "site-$MARKER").commit()
    }

    private fun seedCacheFiles() {
        CACHE_FILES.forEach { path ->
            File(context.cacheDir, path).apply { parentFile?.mkdirs() }.writeText(MARKER)
        }
    }

    /** What an earlier version's AppSearch index left in `files/appsearch`. */
    private fun seedRetiredSearchIndex() {
        File(context.filesDir, "appsearch/icing/document_dir/document_log")
            .apply { parentFile?.mkdirs() }
            .writeText(MARKER)
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun seedImageCache() {
        val cache = checkNotNull(context.imageLoader.diskCache) { "no Coil disk cache" }
        val editor = checkNotNull(cache.openEditor("https://studip.test/blubber/picture.jpg"))
        cache.fileSystem.write(editor.data) { writeUtf8(MARKER) }
        cache.fileSystem.write(editor.metadata) { writeUtf8(MARKER) }
        editor.commit()
    }

    private fun seedNotification() {
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        NewsNotifier(context).notifyNews(
            activityCount = 3,
            courseIds = setOf("c1", "c2"),
            courseNames = listOf("Analysis I", "Logik"),
        )
        assertFalse("notification not posted", notificationManager().activeNotifications.isEmpty())
    }

    private fun seedReminder() {
        val now = System.currentTimeMillis() / 1000
        koin.get<SessionReminderScheduler>().replace(
            listOf(
                SessionReminder(
                    eventId = "e1",
                    fireAt = now + REMINDER_DELAY,
                    start = now + REMINDER_DELAY * 2,
                    title = "Analysis $MARKER",
                    location = "HS $MARKER",
                    leadTime = SessionReminderLeadTime.Minutes30,
                ),
            ),
            nowSeconds = now,
        )
        val pending = WorkManager.getInstance(context).getWorkInfosByTag("session-reminder.").get()
        assertFalse("reminder not planned", pending.isEmpty())
    }

    // MARK: checks

    private fun assertDatabaseEmpty(db: SupportSQLiteDatabase, seeded: List<String>) {
        val remaining = userTables(db).associateWith { table ->
            db.query("SELECT COUNT(*) FROM `$table`").use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }
        }.filterValues { it > 0 }
        assertEquals("tables with rows left", emptyMap<String, Int>(), remaining)
        assertTrue("a table vanished from the check", userTables(db).containsAll(seeded))
    }

    private fun assertTokensGone() {
        val tokenFiles = File(context.applicationInfo.dataDir, "shared_prefs").list().orEmpty()
            .filter { it.startsWith("studapp_tokens_") }
        assertEquals("token files left", emptyList<String>(), tokenFiles)
        val fresh = TokenStorage(context)
        assertNull(fresh.getAccessToken(ORG))
        assertNull(fresh.getRefreshToken(OTHER_ORG))
    }

    private suspend fun assertPreferencesCleared() {
        assertNull("session survived", koin.get<SessionStateRepository>().currentSession())
        val prefs = koin.get<AppPreferences>()
        assertEquals(emptyList<String>(), prefs.pinnedCourseIds.first())
        assertNull(prefs.favoriteMensaId(ORG).first())
        assertEquals(ThemePreference.Dark, prefs.theme.first())
    }

    /** Every file under the app's data directory whose bytes still contain [MARKER]. */
    private fun filesContainingMarker(): List<String> {
        val dataDir = File(context.applicationInfo.dataDir)
        val marker = MARKER.toByteArray()
        return dataDir.walkTopDown()
            .filter { it.isFile && it.readBytes().contains(marker) }
            .map { it.relativeTo(dataDir).path }
            .toList()
    }

    private fun ByteArray.contains(needle: ByteArray): Boolean =
        (0..size - needle.size).any { start -> needle.indices.all { this[start + it] == needle[it] } }

    private fun userTables(db: SupportSQLiteDatabase): List<String> = db.query(
        "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' " +
            "AND name NOT IN ('android_metadata', 'room_master_table')",
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    private fun notificationManager() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private companion object {
        const val MARKER = "PERSONAL-DATA-MARKER-7f3a"
        const val ORG = "org"
        const val OTHER_ORG = "org2"
        const val FAVORITE_CANTEEN = 42
        const val LAST_POLL = 1_750_000_000L
        const val REMINDER_DELAY = 86_400L

        // One file in each cache directory the inventory names.
        val CACHE_FILES = listOf(
            "export/data.pdf",
            "calendar/events.ics",
            "files_provider/f1",
            "$FILES_OPEN_CACHE_DIR/f1/Skript.pdf",
            "$SCAN_CACHE_DIR/page-1.jpg",
        )
    }
}

/**
 * Initialises WorkManager with its default configuration, as the app's
 * startup initializer would (Robolectric does not run it for a plain
 * [Application]). Idempotent across tests in one process.
 */
internal fun initWorkManager(context: Context) {
    if (!WorkManager.isInitialized()) WorkManager.initialize(context, Configuration.Builder().build())
}
