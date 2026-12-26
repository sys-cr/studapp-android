// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.di

import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.room.Room
import de.studapp2.open.BlubberCourseCardViewModel
import de.studapp2.open.BlubberHomeViewModel
import de.studapp2.open.BuildConfig
import de.studapp2.open.DATABASE_NAME
import de.studapp2.open.DeviceSurfaces
import de.studapp2.open.HomeViewModel
import de.studapp2.open.LocalBlubberData
import de.studapp2.open.LocalDataRepositories
import de.studapp2.open.LocalStoreHealth
import de.studapp2.open.MensaViewModel
import de.studapp2.open.PrivacyViewModel
import de.studapp2.open.ProfileViewModel
import de.studapp2.open.RetiredSearchIndex
import de.studapp2.open.RootViewModel
import de.studapp2.open.ServerProblemReporter
import de.studapp2.open.SessionMemoryCaches
import de.studapp2.open.SessionTeardown
import de.studapp2.open.SessionWork
import de.studapp2.open.TeardownRunner
import de.studapp2.open.core.auth.AuthGateway
import de.studapp2.open.core.connect.DeviceRegistrar
import de.studapp2.open.core.connect.InstanceDiscovery
import de.studapp2.open.core.connect.PendingConnectRequests
import de.studapp2.open.core.domain.courseware.CoursewareRepository
import de.studapp2.open.core.domain.courseware.CoursewareSessionCache
import de.studapp2.open.core.domain.mensa.MensaDataProvider
import de.studapp2.open.core.domain.mensa.MensaMenus
import de.studapp2.open.core.repository.AnnouncementRepository
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.BlubberCommentRepository
import de.studapp2.open.core.repository.BlubberDraftRepository
import de.studapp2.open.core.repository.BlubberOutboxRepository
import de.studapp2.open.core.repository.BlubberThreadRepository
import de.studapp2.open.core.repository.CatalogueRepository
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.EventPlaceRepository
import de.studapp2.open.core.repository.EventRepository
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.repository.FileTreeSyncSession
import de.studapp2.open.core.repository.ForumDiscussionRepository
import de.studapp2.open.core.repository.ForumPostingRepository
import de.studapp2.open.core.repository.HiddenAuthorRepository
import de.studapp2.open.core.repository.IcalKeyRepository
import de.studapp2.open.core.repository.MessageRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.repository.ScheduleRepository
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.core.repository.SessionStateRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.data.auth.AuthService
import de.studapp2.open.data.auth.DataStoreAppPreferences
import de.studapp2.open.data.auth.DataStoreBlubberDraftRepository
import de.studapp2.open.data.auth.DataStoreSessionRepository
import de.studapp2.open.data.auth.EncryptedIcalKeyStore
import de.studapp2.open.data.auth.IcalKeyStore
import de.studapp2.open.data.auth.TokenStorage
import de.studapp2.open.data.auth.clearConfirmedDisclaimers
import de.studapp2.open.data.jsonapi.ActivityStreamClient
import de.studapp2.open.data.jsonapi.CoursewareClient
import de.studapp2.open.data.jsonapi.DeviceRegistrationClient
import de.studapp2.open.data.jsonapi.EventPlacesClient
import de.studapp2.open.data.jsonapi.IcalKeyClient
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.jsonapi.JsonApiClientProvider
import de.studapp2.open.data.jsonapi.WebLoginTicketClient
import de.studapp2.open.data.jsonapi.discovery.DiscoveryClient
import de.studapp2.open.data.mensa.CachedMensaRepository
import de.studapp2.open.data.mensa.OpenMensaClient
import de.studapp2.open.data.persistence.ALL_MIGRATIONS
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.repository.AnnouncementRepositoryImpl
import de.studapp2.open.data.persistence.repository.BlubberCommentRepositoryImpl
import de.studapp2.open.data.persistence.repository.BlubberOutboxRepositoryImpl
import de.studapp2.open.data.persistence.repository.BlubberThreadRepositoryImpl
import de.studapp2.open.data.persistence.repository.CatalogueRepositoryImpl
import de.studapp2.open.data.persistence.repository.CourseRepositoryImpl
import de.studapp2.open.data.persistence.repository.EnrolledCourseIdsCache
import de.studapp2.open.data.persistence.repository.EventPlaceRepositoryImpl
import de.studapp2.open.data.persistence.repository.EventRepositoryImpl
import de.studapp2.open.data.persistence.repository.FileRepositoryImpl
import de.studapp2.open.data.persistence.repository.ForumDiscussionRepositoryImpl
import de.studapp2.open.data.persistence.repository.ForumPostingRepositoryImpl
import de.studapp2.open.data.persistence.repository.HiddenAuthorRepositoryImpl
import de.studapp2.open.data.persistence.repository.IcalKeyRepositoryImpl
import de.studapp2.open.data.persistence.repository.MessageReadMarks
import de.studapp2.open.data.persistence.repository.MessageRepositoryImpl
import de.studapp2.open.data.persistence.repository.RoomMensaCache
import de.studapp2.open.data.persistence.repository.RoomOrganizationRepository
import de.studapp2.open.data.persistence.repository.ScheduleRepositoryImpl
import de.studapp2.open.data.persistence.repository.SemesterRepositoryImpl
import de.studapp2.open.data.persistence.repository.UserRepositoryImpl
import de.studapp2.open.data.persistence.sync.DeltaSyncRunner
import de.studapp2.open.data.persistence.sync.RoomSyncStampStore
import de.studapp2.open.data.persistence.sync.SyncResource
import de.studapp2.open.data.persistence.sync.SyncStampStore
import de.studapp2.open.data.sync.BootstrapSyncCoordinator
import de.studapp2.open.data.sync.blubber.BlubberCommentEditor
import de.studapp2.open.data.sync.blubber.BlubberConversationService
import de.studapp2.open.data.sync.blubber.BlubberOutboxWorker
import de.studapp2.open.data.sync.blubber.BlubberSyncService
import de.studapp2.open.data.sync.forum.ForumSyncService
import de.studapp2.open.data.sync.forum.OpenForumReplies
import de.studapp2.open.feature.announcements.AnnouncementsViewModel
import de.studapp2.open.feature.blubber.BlubberChannelViewModel
import de.studapp2.open.feature.blubber.BlubberListViewModel
import de.studapp2.open.feature.blubber.BlubberNewChatViewModel
import de.studapp2.open.feature.blubber.BlubberParticipantsViewModel
import de.studapp2.open.feature.blubber.BlubberStores
import de.studapp2.open.feature.catalogue.CatalogueViewModel
import de.studapp2.open.feature.courses.CoursesViewModel
import de.studapp2.open.feature.courseware.CoursewareCardViewModel
import de.studapp2.open.feature.courseware.CoursewareDestination
import de.studapp2.open.feature.courseware.CoursewareImageLoader
import de.studapp2.open.feature.courseware.CoursewareViewModel
import de.studapp2.open.feature.courseware.isActiveNetworkMetered
import de.studapp2.open.feature.events.CalendarSubscribeViewModel
import de.studapp2.open.feature.events.EventsViewModel
import de.studapp2.open.feature.files.FilesViewModel
import de.studapp2.open.feature.forum.ForumCourses
import de.studapp2.open.feature.forum.ForumListViewModel
import de.studapp2.open.feature.forum.ForumOverviewViewModel
import de.studapp2.open.feature.forum.ForumStores
import de.studapp2.open.feature.forum.ForumThreadViewModel
import de.studapp2.open.feature.login.ConnectViewModel
import de.studapp2.open.feature.messages.MessagesViewModel
import de.studapp2.open.feature.settings.SettingsViewModel
import de.studapp2.open.news.NewsSyncScheduler
import de.studapp2.open.reminders.SessionReminderScheduler
import de.studapp2.open.reminders.SessionReminderSync
import de.studapp2.open.ui.components.blubber.clearBlubberImageCaches
import de.studapp2.open.widget.NextEventWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.viewmodel.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.bind
import org.koin.dsl.module

/** Koin DI module. Registered in [StudApp2Application.onCreate]. */
val appModule = module {

    // ── Persistence ─────────────────────────────────────────────────────────
    single {
        Room.databaseBuilder(androidContext(), AppDatabase::class.java, DATABASE_NAME)
            .apply { ALL_MIGRATIONS.forEach { addMigrations(it) } }
            // Keep a safety net for downgrades only; forward migrations are explicit.
            // A downgrade drops everything: the cache is re-syncable, and keeping
            // tables written by a newer schema would be worse than refetching.
            .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
            .build()
    }
    single { get<AppDatabase>().courseDao() }
    single { get<AppDatabase>().announcementDao() }
    single { get<AppDatabase>().eventDao() }
    single { get<AppDatabase>().semesterDao() }
    single { get<AppDatabase>().messageDao() }
    single { get<AppDatabase>().fileDao() }
    single { get<AppDatabase>().scheduleDao() }
    single { get<AppDatabase>().blubberThreadDao() }
    single { get<AppDatabase>().blubberCommentDao() }
    single { get<AppDatabase>().blubberOutboxDao() }
    single<SyncStampStore> {
        RoomSyncStampStore(get<AppDatabase>().syncStampDao())
    }
    single { DeltaSyncRunner(store = get()) }
    // Shared by the announcement and event aggregations; cleared on sign-out.
    single { EnrolledCourseIdsCache() }

    // ── Auth + session ───────────────────────────────────────────────────────
    single { TokenStorage(androidContext()) }
    single {
        val scope = this
        AuthService(
            androidContext(),
            get(),
            appVersion = BuildConfig.VERSION_NAME,
            // Looked up at each refresh, so the app check follows the site's
            // stored discovery; resolved late, the repository is built later.
            organizationOf = { orgId -> scope.get<OrganizationRepository>().getOrganizationById(orgId) },
            clockOffsetOf = { orgId -> scope.get<JsonApiClientProvider>().clockOffset(orgId) },
        )
    } bind AuthGateway::class
    single<SessionStateRepository> { DataStoreSessionRepository(androidContext()) }
    single<IcalKeyStore> {
        EncryptedIcalKeyStore(androidContext())
    }
    single { DataStoreAppPreferences(androidContext(), get()) } bind AppPreferences::class
    single<BlubberDraftRepository> {
        DataStoreBlubberDraftRepository(androidContext(), beforeSave = get<SessionWork>()::enlistCurrent)
    }
    // OpenMensa canteen data source for the mensa home widget (public data,
    // no auth/PII). One client, so its cap on parallel requests holds app-wide.
    single<MensaDataProvider> {
        OpenMensaClient()
    }
    // Plans and names cached in the account database: hourly refetch, offline
    // fallback, wiped with the database on sign-out.
    single<MensaMenus> {
        CachedMensaRepository(
            client = get(),
            cache = RoomMensaCache(get<AppDatabase>().mensaDao()),
            beforeFetch = get<SessionWork>()::enlistCurrent,
        )
    }

    // ── Organizations ────────────────────────────────────────────────────────
    // Site data comes only from each instance's app-connect discovery; the
    // confirmed site is kept as a snapshot in Room. Used by the connect flow
    // and the org-bound content (features, mensa, institution links).
    single<InstanceDiscovery> { DiscoveryClient(appVersion = BuildConfig.VERSION_NAME) }
    single<OrganizationRepository> {
        RoomOrganizationRepository(
            dao = get<AppDatabase>().organizationDao(),
            discovery = get(),
            appVersion = BuildConfig.VERSION_CODE.toString(),
        )
    }
    // Connect links from the scheme dispatcher, waiting for the connect screen.
    single { PendingConnectRequests() }

    // ── Web-login-ticket (OAuth→web session handover for Stud.IP deeplinks) ──
    factory { (baseUrl: String, orgId: String) ->
        WebLoginTicketClient(
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
            jsonApiBaseUrl = baseUrl,
        )
    }

    // ── Activity-stream (news-notification source) ──
    factory { (baseUrl: String, orgId: String) ->
        ActivityStreamClient(
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    // Coroutines that may still write for the session; stopped by the teardown.
    // So is the news poll: one already underway would post the old account's
    // news after the wipe; the next session schedules it again (MainShell).
    single { SessionWork(cancelBackgroundWork = { NewsSyncScheduler.cancel(androidContext()) }) }

    // Shell-level sink for a failed app call's one-time notice.
    single { ServerProblemReporter() }

    // ── JSON:API client (one shared instance per org, see JsonApiClientProvider) ──
    single {
        val authService = get<AuthService>()
        val sessionWork = get<SessionWork>()
        val problemReporter = get<ServerProblemReporter>()
        JsonApiClientProvider { baseUrl, orgId ->
            JsonApiClient(
                baseUrl = baseUrl,
                // Every request asks for a token first, in the caller's coroutine:
                // enlisting it there lets sign-out stop whatever would write the
                // answer to Room. Expiry-aware: refreshes transparently so requests
                // never carry a stale token after the app has been idle past the
                // access-token lifetime.
                tokenProvider = {
                    sessionWork.enlistCurrent()
                    authService.getValidToken(orgId)
                },
                // Recovery path for a server-side 401 (token revoked before its
                // advertised expiry): force a refresh and retry the request once.
                onUnauthorized = { rejected -> authService.forceRefresh(orgId, rejected) },
                // The plugin refused this account's app access: end the session
                // with a message instead of a bare connection error.
                onAccessRefused = { refusal, stamp -> authService.raiseAccessRefused(orgId, refusal, stamp) },
                // A failed app call surfaces once to the shell as a reportable
                // notice instead of a silent nothing, unless its session is over.
                onProblem = { problem, stamp ->
                    if (stamp == authService.sessionStamp) problemReporter.report(problem)
                },
                sessionStamp = { authService.sessionStamp },
                // Anonymous app version on every JSON:API request; the plugin
                // keeps it only in its error log.
                appVersion = BuildConfig.VERSION_NAME,
            )
        }
    }
    factory { (baseUrl: String, orgId: String) ->
        get<JsonApiClientProvider>().client(baseUrl, orgId)
    }

    // Session-scoped record of which course file trees were already crawled.
    single { FileTreeSyncSession() }

    // ── Courseware (read only, in memory, cleared with the session) ──────────
    single { CoursewareSessionCache() }
    factory { (baseUrl: String, orgId: String) ->
        CoursewareRepository(
            source = CoursewareClient(get(parameters = { parametersOf(baseUrl, orgId) })),
            cache = get(),
            orgId = orgId,
            // Fixed lines with a failure kind only: no titles, texts or ids.
            log = { line -> Log.i("Courseware", line) },
        )
    }

    single { SessionReminderScheduler(androidContext()) }
    single { SessionReminderSync(androidContext(), get(), get()) }

    // ── Repositories (bound to their core interface types) ──────────────────
    factory<CourseRepository> { (baseUrl: String, orgId: String) ->
        CourseRepositoryImpl(
            courseDao = get(),
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }
    factory<AnnouncementRepository> { (baseUrl: String, orgId: String) ->
        AnnouncementRepositoryImpl(
            dao = get(),
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
            deltaSync = get(),
            enrolledCourses = get(),
        )
    }
    factory<EventRepository> { (baseUrl: String, orgId: String) ->
        EventRepositoryImpl(
            dao = get(),
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
            deltaSync = get(),
            enrolledCourses = get(),
            // The calendar route, where the discovery names it, and the
            // colour groups it carries for the courses.
            organizations = get(),
            courseDao = get(),
        )
    }
    // Places of course dates: asked live from the route the site's discovery names.
    factory<EventPlaceRepository> { (baseUrl: String, orgId: String) ->
        EventPlaceRepositoryImpl(
            client = EventPlacesClient(get(parameters = { parametersOf(baseUrl, orgId) })),
            organizations = get(),
            orgId = orgId,
        )
    }
    // Calendar key of the signed-in person: only where the discovery names the route.
    factory<IcalKeyRepository> { (baseUrl: String, orgId: String) ->
        IcalKeyRepositoryImpl(
            client = IcalKeyClient(get(parameters = { parametersOf(baseUrl, orgId) })),
            organizations = get(),
            orgId = orgId,
        )
    }
    single<BlubberThreadRepository> { BlubberThreadRepositoryImpl(get()) }
    single<BlubberCommentRepository> { BlubberCommentRepositoryImpl(get()) }
    single<BlubberOutboxRepository> { BlubberOutboxRepositoryImpl(get()) }
    single<HiddenAuthorRepository> { HiddenAuthorRepositoryImpl(get<AppDatabase>().hiddenAuthorDao()) }
    single<ForumDiscussionRepository> { ForumDiscussionRepositoryImpl(get<AppDatabase>().forumDao()) }
    single<ForumPostingRepository> { ForumPostingRepositoryImpl(get<AppDatabase>().forumDao()) }
    factory { (baseUrl: String, orgId: String) ->
        ForumSyncService(
            client = get(parameters = { parametersOf(baseUrl, orgId) }),
            discussions = get(),
            postings = get(),
            openReplies = get(),
        )
    }
    single { OpenForumReplies() }
    single { BlubberStores(threads = get(), comments = get(), outbox = get()) }
    single { LocalBlubberData(outbox = get(), drafts = get(), comments = get(), threads = get()) }
    factory { (baseUrl: String, orgId: String) ->
        BlubberSyncService(
            client = get(parameters = { parametersOf(baseUrl, orgId) }),
            threadRepository = get(),
            commentRepository = get(),
        )
    }
    factory { (baseUrl: String, orgId: String) ->
        BlubberOutboxWorker(
            client = get(parameters = { parametersOf(baseUrl, orgId) }),
            outboxRepository = get(),
            commentRepository = get(),
            beforeSave = get<SessionWork>()::enlistCurrent,
        )
    }
    factory { (baseUrl: String, orgId: String) ->
        BlubberCommentEditor(
            client = get(parameters = { parametersOf(baseUrl, orgId) }),
            commentRepository = get(),
        )
    }
    factory { (baseUrl: String, orgId: String) ->
        BlubberConversationService(
            client = get(parameters = { parametersOf(baseUrl, orgId) }),
            threadRepository = get(),
            commentRepository = get(),
            draftRepository = get(),
        )
    }
    single { MessageReadMarks() }
    factory<MessageRepository> { (baseUrl: String, orgId: String) ->
        MessageRepositoryImpl(
            dao = get(),
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
            deltaSync = get(),
            readMarks = get(),
        )
    }
    factory<ScheduleRepository> { (baseUrl: String, orgId: String) ->
        ScheduleRepositoryImpl(
            dao = get(),
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }
    factory<FileRepository> { (baseUrl: String, orgId: String) ->
        FileRepositoryImpl(
            dao = get(),
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
            treeSession = get(),
        )
    }
    factory<CatalogueRepository> { (baseUrl: String, orgId: String) ->
        CatalogueRepositoryImpl(
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }
    factory<UserRepository> { (baseUrl: String, orgId: String) ->
        UserRepositoryImpl(
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
            profileDao = get<AppDatabase>().userProfileDao(),
        )
    }
    factory<SemesterRepository> { (baseUrl: String, orgId: String) ->
        SemesterRepositoryImpl(
            dao = get(),
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    // ── Sync ─────────────────────────────────────────────────────────────────
    factory { (baseUrl: String, orgId: String) ->
        BootstrapSyncCoordinator(
            jsonApiClient = get(parameters = { parametersOf(baseUrl, orgId) }),
            courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            announcementRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            semesterDao = get(),
            eventRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            messageRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    // ── Teardown ─────────────────────────────────────────────────────────────
    // One instance behind sign-out and the privacy erase action.
    single {
        val preferences = get<DataStoreAppPreferences>()
        SessionTeardown(
            database = get(),
            authService = get(),
            clearAccountPreferences = preferences::clearAccountScoped,
            forgetConfirmedNotices = { clearConfirmedDisclaimers(androidContext()) },
            // The widget draws from Room and the session; once both are empty it
            // only needs to be told to draw again, or the previous account's
            // next appointment stays on the home screen until Glance refreshes.
            deviceSurfaces = DeviceSurfaces(
                refreshHomeWidgets = { NextEventWidget.redraw(androidContext()) },
                clearReminders = { get<SessionReminderScheduler>().clear() },
            ),
            cacheRoot = androidContext().cacheDir,
            memoryCaches = SessionMemoryCaches(
                jsonApiClients = get(),
                fileTreeSession = get(),
                enrolledCourseIds = get(),
                courseware = get(),
                serverProblems = get(),
                messageReadMarks = get(),
                openForumReplies = get(),
            ),
            sessionRepository = get(),
            clearDeviceTraces = {
                clearBlubberImageCaches(androidContext())
                // Left by earlier versions, should the start-up cleanup not have run yet.
                check(RetiredSearchIndex.delete(androidContext())) { "search index not deleted" }
                // Download notifications carry file names of the old account.
                NotificationManagerCompat.from(androidContext()).cancelAll()
            },
            sessionWork = get(),
        )
    }
    // The wipe outlives every screen: it runs in its own application-wide
    // scope, never in a composition or ViewModel scope.
    single { TeardownRunner(teardown = get(), scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) }

    // ── ViewModels ───────────────────────────────────────────────────────────
    viewModel {
        RootViewModel(
            sessionRepository = get(),
            authService = get(),
            teardown = get(),
            organizations = get(),
            appPreferences = get(),
            pendingConnect = get(),
            storeHealth = LocalStoreHealth(androidContext()) { get() },
            serverProblems = get(),
        )
    }
    viewModel { SettingsViewModel(prefs = get()) }
    viewModel { (orgId: String, baseUrl: String) ->
        HomeViewModel(
            orgId = orgId,
            eventRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            announcementRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            semesterRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            appPreferences = get(),
            messageRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            fileRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            organizationRepository = get(),
        )
    }
    viewModel { MensaViewModel(menus = get()) }
    viewModel { (orgId: String, baseUrl: String) ->
        ProfileViewModel(
            orgId = orgId,
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        CalendarSubscribeViewModel(
            orgId = orgId,
            jsonApiBaseUrl = baseUrl,
            prefs = get(),
            keys = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        CatalogueViewModel(
            orgId = orgId,
            repository = get(parameters = { parametersOf(baseUrl, orgId) }),
            prefs = get(),
            courses = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        PrivacyViewModel(
            orgId = orgId,
            repositories = LocalDataRepositories(
                courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
                announcementRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
                eventRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
                messageRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
                userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
                fileRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
                blubberThreadRepository = get(),
                blubberCommentRepository = get(),
                blubberOutboxRepository = get(),
                blubberDraftRepository = get(),
                scheduleRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
                forumDiscussionRepository = get(),
                forumPostingRepository = get(),
                hiddenAuthorRepository = get(),
                sessionRepository = get(),
            ),
            preferences = get(),
            teardown = get(),
        )
    }

    viewModel {
        val scope = this
        val authService = get<AuthService>()
        val clients = get<JsonApiClientProvider>()
        ConnectViewModel(
            discovery = get(),
            authGateway = authService,
            registrar = DeviceRegistrar { org ->
                DeviceRegistrationClient(clients.client(org.jsonApiBaseUrl, org.id))
                    .register(authService.deviceIdentity(org))
            },
            organizations = get(),
            sessionRepository = get(),
            pendingConnect = get(),
            accountName = { org ->
                scope.get<UserRepository>(parameters = { parametersOf(org.jsonApiBaseUrl, org.id) })
                    .fetchProfile(org.id, refresh = true)?.fullName
            },
            confirmNotice = { siteId, version ->
                scope.get<AppPreferences>().setConfirmedDisclaimerVersion(siteId, version)
            },
            debugBuild = BuildConfig.DEBUG,
            savedState = get(),
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        CoursesViewModel(
            courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            semesterRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            announcementRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            eventRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            messageRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            appPreferences = get(),
            orgId = orgId,
            eventPlaces = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        EventsViewModel(
            repository = get(parameters = { parametersOf(baseUrl, orgId) }),
            scheduleRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            semesterRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            orgId = orgId,
            eventPlaces = get(parameters = { parametersOf(baseUrl, orgId) }),
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        AnnouncementsViewModel(
            repository = get(parameters = { parametersOf(baseUrl, orgId) }),
            courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            orgId = orgId,
            hasSynced = { get<SyncStampStore>().read(orgId, SyncResource.NEWS)?.lastSuccessAt != null },
        )
    }

    viewModel { (orgId: String, baseUrl: String, courseId: String) ->
        BlubberCourseCardViewModel(
            syncService = get(parameters = { parametersOf(baseUrl, orgId) }),
            threadRepository = get(),
            organizationRepository = get(),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            hiddenAuthors = get(),
            orgId = orgId,
            courseId = courseId,
        )
    }

    viewModel { params ->
        CoursewareCardViewModel(
            repository = get(parameters = { parametersOf(params.get<String>(1), params.get<String>(0)) }),
            courseId = params[2],
            enabled = params[3],
        )
    }

    viewModel { params ->
        val orgId: String = params[0]
        val baseUrl: String = params[1]
        val repository: CoursewareRepository = get(parameters = { parametersOf(baseUrl, orgId) })
        val files: FileRepository = get(parameters = { parametersOf(baseUrl, orgId) })
        CoursewareViewModel(
            repository = repository,
            files = files,
            courseId = params[2],
            orgId = orgId,
            images = CoursewareImageLoader(repository, files),
            isMetered = { isActiveNetworkMetered(androidContext()) },
            startUnitId = params.values.getOrNull(3) as? String,
            lastPage = params.values.getOrNull(4) as? CoursewareDestination.Page,
        )
    }

    viewModel { (orgId: String, baseUrl: String, courseId: String) ->
        ForumListViewModel(
            syncService = get(parameters = { parametersOf(baseUrl, orgId) }),
            stores = ForumStores(discussions = get(), postings = get()),
            hiddenAuthors = get(),
            orgId = orgId,
            courseId = courseId,
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        ForumOverviewViewModel(
            syncService = get(parameters = { parametersOf(baseUrl, orgId) }),
            stores = ForumStores(discussions = get(), postings = get()),
            forumCourses = ForumCourses(
                courses = get(parameters = { parametersOf(baseUrl, orgId) }),
                semesters = get(parameters = { parametersOf(baseUrl, orgId) }),
            ),
            hiddenAuthors = get(),
            orgId = orgId,
        )
    }

    viewModel { params ->
        val orgId: String = params[0]
        val baseUrl: String = params[1]
        ForumThreadViewModel(
            syncService = get(parameters = { parametersOf(baseUrl, orgId) }),
            stores = ForumStores(discussions = get(), postings = get()),
            hiddenAuthors = get(),
            organizations = get(),
            users = get(parameters = { parametersOf(baseUrl, orgId) }),
            orgId = orgId,
            courseId = params[2],
            discussionId = params[3],
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        BlubberHomeViewModel(
            syncService = get(parameters = { parametersOf(baseUrl, orgId) }),
            organizationRepository = get(),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            hiddenAuthors = get(),
            orgId = orgId,
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        BlubberListViewModel(
            syncService = get(parameters = { parametersOf(baseUrl, orgId) }),
            stores = get(),
            courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            organizationRepository = get(),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            hiddenAuthors = get(),
            orgId = orgId,
        )
    }

    viewModel { (orgId: String, baseUrl: String, threadId: String) ->
        BlubberChannelViewModel(
            syncService = get(parameters = { parametersOf(baseUrl, orgId) }),
            outboxWorker = get(parameters = { parametersOf(baseUrl, orgId) }),
            commentEditor = get(parameters = { parametersOf(baseUrl, orgId) }),
            conversationService = get(parameters = { parametersOf(baseUrl, orgId) }),
            stores = get(),
            organizationRepository = get(),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            hiddenAuthors = get(),
            orgId = orgId,
            threadId = threadId,
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        BlubberNewChatViewModel(
            conversationService = get(parameters = { parametersOf(baseUrl, orgId) }),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            orgId = orgId,
        )
    }

    viewModel { (orgId: String, baseUrl: String, threadId: String) ->
        BlubberParticipantsViewModel(
            conversationService = get(parameters = { parametersOf(baseUrl, orgId) }),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            orgId = orgId,
            threadId = threadId,
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        MessagesViewModel(
            repository = get(parameters = { parametersOf(baseUrl, orgId) }),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            organizationRepository = get(),
            orgId = orgId,
            hiddenAuthors = get(),
        )
    }

    viewModel { (orgId: String, baseUrl: String) ->
        FilesViewModel(
            courseRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            fileRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            semesterRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            userRepository = get(parameters = { parametersOf(baseUrl, orgId) }),
            orgId = orgId,
        )
    }
}
