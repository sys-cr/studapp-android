// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.storage

import java.io.File

/** What sign-out does with a storage location. */
internal enum class Retention {
    /** Holds data of the signed-in account; the teardown must leave it empty. */
    WIPED,

    /** Survives sign-out, but goes with "delete all local data"; [StorageLocation.reason] says why. */
    ERASED_ON_REQUEST,

    /** Deliberately survives sign-out; [StorageLocation.reason] says why. */
    KEPT,
}

/** The Android APIs that create a storage location, as they appear in source. */
internal enum class StorageApi(pattern: String) {
    SHARED_PREFERENCES("""getSharedPreferences\("""),

    // Each Keystore-sealed store (openSecurePreferences); the plain file below
    // it is a SHARED_PREFERENCES line of the opener.
    ENCRYPTED_PREFERENCES("""EncryptedSharedPreferences\.create\(|openSecurePreferences\(context,"""),
    DATASTORE("""preferencesDataStore\(|\bdataStore\("""),
    ROOM("""Room\.(databaseBuilder|inMemoryDatabaseBuilder)\("""),
    CACHE_DIR("""\bcacheDir\b|externalCacheDir|codeCacheDir"""),
    FILES_DIR(
        """\bfilesDir\b|noBackupFilesDir|getExternalFilesDir\(|openFileOutput\(|getDir\(""" +
            """|getDatabasePath\(|\bdataDir\b""",
    ),
    IMAGE_CACHE("""\bAsyncImage\(|rememberAsyncImagePainter\(|\bimageLoader\b|ImageLoader\.Builder\("""),
    NOTIFICATION("""\.notify\("""),
    MEDIA_STORE("""MediaStore\.[A-Za-z.]*EXTERNAL_CONTENT_URI"""),
    WORK_INPUT("""setInputData\("""),

    // A Keystore key attested for a site (Key Attestation): it names the app to the site.
    ATTESTED_KEY("""setAttestationChallenge\("""),
    ;

    val regex = Regex(pattern)
}

/** One line of production code that uses [api]; [file] is relative to the repository root. */
internal data class Declaration(val file: String, val api: StorageApi)

/**
 * A place the app keeps data in.
 *
 * @property declaredAt Every source line that creates or writes it. The guard
 *   test holds this against a scan of the production sources.
 */
internal data class StorageLocation(
    val name: String,
    val retention: Retention,
    val reason: String,
    val declaredAt: List<Declaration>,
)

/**
 * Every storage location of the app, in one list.
 *
 * Sign-out can only wipe what somebody remembered to wipe. A location added
 * without that (files opened in an external viewer, scanned pages) slips past
 * a test that only checks a few known directory names.
 * [StorageInventoryGuardTest] fails for any storage API used in
 * production code that is not listed here, and [SessionTeardownStorageTest]
 * seeds every [Retention.WIPED] entry and checks the real teardown empties it, and what
 * [Retention.ERASED_ON_REQUEST] keeps until all local data is deleted.
 *
 * Adding a location: list it here, make the teardown clear it (or mark it
 * [Retention.KEPT] with a reason), and seed it in the storage test.
 */
internal object StorageInventory {
    private const val APP = "app/src/main/kotlin/de/studapp2/open"
    private const val AUTH = "data/auth/src/main/kotlin/de/studapp2/open/data/auth"
    private const val FEATURE = "feature/%s/src/main/kotlin/de/studapp2/open/feature/%s"
    private const val BLUBBER_UI = "ui/src/main/kotlin/de/studapp2/open/ui/components/blubber"

    private fun feature(module: String, file: String) = "${FEATURE.format(module, module)}/$file"

    val locations = listOf(
        StorageLocation(
            name = "Room database studapp.db (all cached Stud.IP data, delta-sync stamps, Blubber outbox, " +
                "hidden people)",
            retention = Retention.WIPED,
            reason = "account data",
            declaredAt = listOf(
                Declaration("$APP/di/AppModule.kt", StorageApi.ROOM),
                // Recovery from an unreadable file: deletes the database itself.
                Declaration("$APP/LocalStoreHealth.kt", StorageApi.FILES_DIR),
            ),
        ),
        StorageLocation(
            name = "shared_prefs/studapp_tokens_<org> (OAuth tokens, device id, name of the device key; values " +
                "sealed by a Keystore key)",
            retention = Retention.WIPED,
            reason = "credentials",
            declaredAt = listOf(
                Declaration("$AUTH/TokenStorage.kt", StorageApi.ENCRYPTED_PREFERENCES),
                // The shared opener: the plain file under the sealed values (also of the iCal keys).
                Declaration("$AUTH/SecurePreferences.kt", StorageApi.SHARED_PREFERENCES),
                // Reads a file of the old EncryptedSharedPreferences format once, to migrate it in place.
                Declaration("$AUTH/LegacyEncryptedPreferences.kt", StorageApi.SHARED_PREFERENCES),
                // Lists shared_prefs to find the token files of every org.
                Declaration("$AUTH/TokenStorage.kt", StorageApi.FILES_DIR),
            ),
        ),
        StorageLocation(
            name = "AndroidKeyStore studapp_attest_<hash of org>_<uuid> (the device keys a site attested, app check)",
            retention = Retention.WIPED,
            reason = "device credential bound to the connection",
            declaredAt = listOf(Declaration("$AUTH/attestation/DeviceKeyProvider.kt", StorageApi.ATTESTED_KEY)),
        ),
        StorageLocation(
            name = "shared_prefs/studapp_ical_keys (personal iCal keys, values sealed by a Keystore key)",
            retention = Retention.WIPED,
            reason = "calendar read secret",
            declaredAt = listOf(Declaration("$AUTH/IcalKeyStore.kt", StorageApi.ENCRYPTED_PREFERENCES)),
        ),
        StorageLocation(
            name = "shared_prefs/studapp_auth_flags (fresh-sign-in flag)",
            retention = Retention.KEPT,
            reason = "set BY sign-out, so the next sign-in cannot reuse the browser session; no account data",
            declaredAt = listOf(Declaration("$AUTH/FreshSignIn.kt", StorageApi.SHARED_PREFERENCES)),
        ),
        StorageLocation(
            name = "shared_prefs/studapp_session_signals (a session end waiting for the app: the site's host)",
            retention = Retention.WIPED,
            reason = "names the site; taken at the next start, dropped by sign-out",
            declaredAt = listOf(Declaration("$AUTH/SessionEndSignals.kt", StorageApi.SHARED_PREFERENCES)),
        ),
        StorageLocation(
            name = "datastore/studapp_session (signed-in session)",
            retention = Retention.WIPED,
            reason = "account data",
            declaredAt = listOf(Declaration("$AUTH/DataStoreSessionRepository.kt", StorageApi.DATASTORE)),
        ),
        StorageLocation(
            name = "datastore/studapp_app_prefs (pins, widget layout, canteen, poll cursor, " +
                "unfinished private chat; device settings)",
            retention = Retention.WIPED,
            reason = "account-scoped keys are wiped; theme, colour scheme, accessibility, device search, reminder " +
                "choice and toggles are device choices and stay",
            declaredAt = listOf(Declaration("$AUTH/DataStoreAppPreferences.kt", StorageApi.DATASTORE)),
        ),
        StorageLocation(
            name = "datastore/studapp_app_prefs, disclaimer_confirmed_<org> (operator notice confirmed per site)",
            retention = Retention.ERASED_ON_REQUEST,
            reason = "kept so signing in again does not ask for an unchanged notice; names the site, so deleting " +
                "all local data removes it (declared with the preferences above)",
            declaredAt = emptyList(),
        ),
        StorageLocation(
            name = "cache/ root handed to the teardown",
            retention = Retention.WIPED,
            reason = "the teardown deletes the listed subdirectories below it",
            declaredAt = listOf(Declaration("$APP/di/AppModule.kt", StorageApi.CACHE_DIR)),
        ),
        StorageLocation(
            name = "cache/export (data export, schedule PDF, participant CSV)",
            retention = Retention.WIPED,
            reason = "personal content shared with other apps",
            declaredAt = listOf(
                Declaration("$APP/DataExportPdf.kt", StorageApi.CACHE_DIR),
                Declaration("$APP/DataExportRoute.kt", StorageApi.CACHE_DIR),
                Declaration(feature("courses", "ParticipantList.kt"), StorageApi.CACHE_DIR),
                Declaration(feature("events", "SchedulePdf.kt"), StorageApi.CACHE_DIR),
            ),
        ),
        StorageLocation(
            name = "cache/calendar (.ics exports)",
            retention = Retention.WIPED,
            reason = "personal content shared with other apps",
            declaredAt = listOf(Declaration(feature("events", "CalendarExport.kt"), StorageApi.CACHE_DIR)),
        ),
        StorageLocation(
            name = "cache/files_provider (files fetched for the system file browser)",
            retention = Retention.WIPED,
            reason = "course files",
            declaredAt = listOf(Declaration("$APP/files/StudIpDocumentsProvider.kt", StorageApi.CACHE_DIR)),
        ),
        StorageLocation(
            name = "cache/files_open (copies handed to an external viewer)",
            retention = Retention.WIPED,
            reason = "course files, also those opened from Courseware blocks",
            declaredAt = listOf(
                Declaration("ui/src/main/kotlin/de/studapp2/open/ui/files/ViewedFiles.kt", StorageApi.CACHE_DIR),
                // Deletes copies more than a day old here and in cache/scan.
                Declaration(feature("files", "InterruptedDownloads.kt"), StorageApi.CACHE_DIR),
            ),
        ),
        StorageLocation(
            name = "cache/scan (photographed pages, the PDF made from them and the text read from them)",
            retention = Retention.WIPED,
            reason = "personal documents",
            declaredAt = listOf(Declaration(feature("files", "DocumentCapture.kt"), StorageApi.CACHE_DIR)),
        ),
        StorageLocation(
            name = "files/tessdata (the recognition data, unpacked out of the app package)",
            retention = Retention.KEPT,
            reason = "a copy of files shipped with the app; carries nothing of the account",
            declaredAt = listOf(Declaration(feature("files", "ScanTextRecognition.kt"), StorageApi.FILES_DIR)),
        ),
        StorageLocation(
            name = "cache/image_cache (Coil disk cache: Blubber pictures)",
            retention = Retention.WIPED,
            reason = "pictures from private chats",
            declaredAt = listOf(
                Declaration("$BLUBBER_UI/BlubberMedia.kt", StorageApi.IMAGE_CACHE),
                // Author pictures go through the same loader and cache.
                Declaration("$BLUBBER_UI/BlubberMessageBubble.kt", StorageApi.IMAGE_CACHE),
                Declaration("$BLUBBER_UI/BlubberImageCache.kt", StorageApi.IMAGE_CACHE),
                // The hardened loader (no redirects, TLS floor) keeps Coil's default disk cache.
                Declaration("$BLUBBER_UI/BlubberImageLoader.kt", StorageApi.IMAGE_CACHE),
            ),
        ),
        StorageLocation(
            name = "files/appsearch (the search index of earlier versions)",
            retention = Retention.WIPED,
            reason = "course, news and file titles; no longer written, deleted at app start and at sign-out",
            declaredAt = listOf(Declaration("$APP/RetiredSearchIndex.kt", StorageApi.FILES_DIR)),
        ),
        StorageLocation(
            name = "posted notifications (news, confirmed places, downloads, session reminders)",
            retention = Retention.WIPED,
            reason = "news titles, file names, course titles and rooms",
            declaredAt = listOf(
                Declaration("$APP/news/NewsNotifier.kt", StorageApi.NOTIFICATION),
                Declaration(feature("files", "DownloadNotifier.kt"), StorageApi.NOTIFICATION),
                Declaration("$APP/reminders/SessionReminderWorker.kt", StorageApi.NOTIFICATION),
            ),
        ),
        StorageLocation(
            name = "public Downloads (MediaStore)",
            retention = Retention.KEPT,
            reason = "a file the user explicitly saved is the user's, not the app's cache",
            declaredAt = listOf(
                Declaration(feature("files", "FileHandler.kt"), StorageApi.MEDIA_STORE),
                // Only deletes the unfinished entries of downloads that ended with the process.
                Declaration(feature("files", "InterruptedDownloads.kt"), StorageApi.MEDIA_STORE),
            ),
        ),
        StorageLocation(
            name = "Room table hidden_authors (people hidden on this device, per org)",
            retention = Retention.WIPED,
            reason = "names and ids of other users; a table of studapp.db, so the database wipe covers it " +
                "(declared with the Room database above)",
            declaredAt = emptyList(),
        ),
        StorageLocation(
            name = "Room tables forum_discussions, forum_postings (threads, postings with authors and " +
                "reactions, per org)",
            retention = Retention.WIPED,
            reason = "names and texts of other users; tables of studapp.db, so the database wipe covers them " +
                "(declared with the Room database above)",
            declaredAt = emptyList(),
        ),
        StorageLocation(
            name = "Room tables mensa_days, mensa_canteens (OpenMensa plans and canteen names, per org)",
            retention = Retention.WIPED,
            reason = "public menus, but they name the user's university; tables of studapp.db, so the database " +
                "wipe covers them (declared with the Room database above)",
            declaredAt = emptyList(),
        ),
        StorageLocation(
            name = "WorkManager database (planned session reminders: session id and start only)",
            retention = Retention.WIPED,
            reason = "title and room are read from Room when a reminder fires; the teardown cancels the plan",
            declaredAt = listOf(Declaration("$APP/reminders/SessionReminderScheduler.kt", StorageApi.WORK_INPUT)),
        ),
        StorageLocation(
            name = "WorkManager database (news poll schedule)",
            retention = Retention.KEPT,
            reason = "carries no input data; the teardown cancels the poll itself (see BackgroundWorkWiringTest)",
            declaredAt = emptyList(),
        ),
    )

    /** Every declaration, one entry per source line. */
    val declarations: List<Declaration> get() = locations.flatMap { it.declaredAt }
}

/** Scans the production sources of every module for [StorageApi] uses. */
internal object ProductionSources {
    private val MODULE_DIRS = listOf("app", "core", "data", "feature", "ui")

    /** The repository root, found from the test's working directory (a module directory). */
    val root: File by lazy {
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile && File(it, "app").isDirectory }
    }

    /** Every Kotlin file under a `src/main` directory, relative path to text. */
    fun kotlinFiles(): Map<String, String> = MODULE_DIRS.map { File(root, it) }
        .flatMap { dir -> dir.walkTopDown().filter { it.isMainKotlin() }.toList() }
        .associate { it.relativeTo(root).invariantSeparatorsPath to it.readText() }

    /** One [Declaration] per code line and API it uses; imports and comments do not count. */
    fun storageDeclarations(): List<Declaration> = kotlinFiles().flatMap { (path, text) ->
        text.lineSequence()
            .map { it.trim() }
            .filterNot { line -> NOT_CODE.any { line.startsWith(it) } }
            .flatMap { line -> StorageApi.entries.filter { it.regex.containsMatchIn(line) } }
            .map { api -> Declaration(path, api) }
            .toList()
    }

    private val NOT_CODE = listOf("import ", "//", "*", "/*")

    private fun File.isMainKotlin(): Boolean {
        val path = invariantSeparatorsPath
        return isFile && extension == "kt" && "/src/main/" in path && "/build/" !in path
    }
}
