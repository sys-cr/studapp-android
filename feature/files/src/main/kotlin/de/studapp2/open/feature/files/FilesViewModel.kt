// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.Course
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.core.domain.Folder
import de.studapp2.open.core.domain.Semester
import de.studapp2.open.core.domain.SemesterSelector
import de.studapp2.open.core.repository.CourseRepository
import de.studapp2.open.core.repository.FileRepository
import de.studapp2.open.core.repository.PERSONAL_FILES_COURSE_ID
import de.studapp2.open.core.repository.SemesterRepository
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.util.RunningKeys
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.OutputStream

/**
 * Drives the course-scoped file browser, mirroring the iOS Files tab: a course
 * list at the root, then a lazily-synced folder tree (subfolders + file-refs).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FilesViewModel(
    private val courseRepository: CourseRepository,
    private val fileRepository: FileRepository,
    private val semesterRepository: SemesterRepository,
    private val userRepository: UserRepository,
    private val orgId: String,
) : ViewModel() {

    // Current user id, for the "uploaded by me" recent-files section. Null until
    // the profile resolves; the section then stays empty (mirrors iOS).
    private val currentUserId = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            currentUserId.value = suspendCatching { userRepository.fetchProfile(orgId)?.id }.getOrNull()
        }
    }

    /** Records that [fileId] was opened, so it surfaces in the "opened" section. */
    fun recordFileOpen(fileId: String) {
        viewModelScope.launch { suspendCatching { fileRepository.recordFileOpen(fileId, orgId) } }
    }

    /** The four recent-files sections, mirroring iOS RecentFilesSection. */
    fun openedFiles(limit: Int): Flow<List<FileRef>> = fileRepository.openedFiles(orgId, limit)
    fun uploadedByMeFiles(limit: Int): Flow<List<FileRef>> = currentUserId.flatMapLatest { id ->
        if (id == null) {
            flowOf(emptyList())
        } else {
            fileRepository.uploadedByMeFiles(orgId, id, limit)
        }
    }
    fun providedFiles(limit: Int): Flow<List<FileRef>> = currentUserId.flatMapLatest { id ->
        fileRepository.providedFiles(orgId, id, limit)
    }
    fun personalFiles(limit: Int): Flow<List<FileRef>> = fileRepository.personalFiles(orgId, limit)

    /** Visible semesters for the Files-root picker (mirrors the iOS Files tab). */
    val semesters: StateFlow<List<Semester>> =
        semesterRepository.getVisibleSemesters(orgId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val overrideSemesterIdState = MutableStateFlow<String?>(null)

    /** Selected semester – user override, else the current semester. */
    val selectedSemester: StateFlow<Semester?> =
        combine(semesters, overrideSemesterIdState) { sems, override ->
            sems.find { it.id == override }
                ?: SemesterSelector.currentSemester(
                    sems,
                    System.currentTimeMillis() / 1000,
                )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Course list for the Files root, filtered to the selected semester. */
    val courses: StateFlow<List<Course>> = selectedSemester
        .flatMapLatest { sem ->
            if (sem == null) {
                courseRepository.getAllCourses(orgId)
            } else {
                courseRepository.getCoursesForSemester(sem.id, orgId)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val coursesFailed = MutableStateFlow(false)
    private val previewsFailed = MutableStateFlow(false)

    /**
     * True when the last fetch of the courses or of a course's files failed. With
     * an empty list the Files root then shows an error and a retry instead of a
     * false "no files" state.
     */
    val loadError: StateFlow<Boolean> = combine(coursesFailed, previewsFailed) { courses, previews ->
        courses || previews
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Switch the Files-root semester filter. */
    fun switchSemester(semesterId: String) {
        overrideSemesterIdState.value = semesterId
        viewModelScope.launch { syncCourses(semesterId) }
    }

    private suspend fun syncCourses(semesterId: String) {
        previewsFailed.value = false
        runningSyncs.update { it + 1 }
        try {
            val result = suspendCatching { courseRepository.syncCoursesForSemester(semesterId, orgId) }
            coursesFailed.value = result.isFailure
        } finally {
            runningSyncs.update { it - 1 }
        }
    }

    /**
     * The semester on screen; fetches the semesters when none are stored yet.
     * Blank when there is none, which stands for the courses of every semester.
     */
    private suspend fun semesterIdToSync(): String {
        selectedSemester.value?.let { return it.id }
        if (semesterRepository.getVisibleSemesters(orgId).first().isEmpty()) {
            suspendCatching { semesterRepository.syncSemesters(orgId) }
        }
        val stored = semesterRepository.getVisibleSemesters(orgId).first()
        return SemesterSelector.currentSemester(stored, System.currentTimeMillis() / 1000)?.id.orEmpty()
    }

    /** Pull-to-refresh for the Files root: re-syncs the selected semester's courses. */
    fun refreshCourses() {
        viewModelScope.launch {
            _refreshing.value = true
            syncCourses(semesterIdToSync())
            // Pull-to-refresh means "give me current data", so the per-session
            // skip is bypassed for the courses actually on screen.
            val previews = courses.value.map { syncCoursePreview(it.id, force = true) }
            _refreshing.value = false
            previews.joinAll()
            val failed = coursesFailed.value || previewsFailed.value
            // Without files the screen shows the failure itself.
            if (failed && courseGroups.value.isNotEmpty()) refreshFailures.send(Unit)
        }
    }

    /** Retry affordance for the Files-root error state. */
    fun retryLoad() = refreshCourses()

    fun rootFolders(courseId: String): Flow<List<Folder>> = fileRepository.getCourseRootFolders(courseId, orgId)

    fun subfolders(folderId: String): Flow<List<Folder>> = fileRepository.getSubfolders(folderId, orgId)

    fun files(folderId: String): Flow<List<FileRef>> = fileRepository.getFiles(folderId, orgId)

    /** The folder itself (for its server-authority `isWritable` flag). */
    suspend fun folder(folderId: String): Folder? = fileRepository.getFolder(folderId, orgId)

    /**
     * The course blocks of the Files root: the selected semester's courses with
     * their cached files, only courses that have files, newest block first.
     */
    val courseGroups: StateFlow<List<CourseFileGroup>> = courses
        .flatMapLatest { list ->
            if (list.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(list.map { course -> fileRepository.getCourseFiles(course.id, orgId).map { course to it } }) {
                    groupCourseFiles(it.toList())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val runningSyncs = MutableStateFlow(0)

    /** True while the Files root's courses or their files are being fetched. */
    val loadingFiles: StateFlow<Boolean> = runningSyncs
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Fetches the files of [courseIds] for the Files root, once per session each. */
    fun syncCoursePreviews(courseIds: List<String>) {
        courseIds.forEach { syncCoursePreview(it) }
    }

    /** Lazily syncs a course's root folders + their files for the inline preview.
     *  Skipped when this session already crawled the course; [force] (pull-to-
     *  refresh) crawls again. */
    fun syncCoursePreview(courseId: String, force: Boolean = false): Job {
        runningSyncs.update { it + 1 }
        return viewModelScope.launch {
            try {
                // Bounded: a refresh over many courses must not fan out unbounded crawls.
                val result = crawlGate.withPermit {
                    suspendCatching { fileRepository.syncCourseFilesPreview(courseId, orgId, force) }
                }
                if (result.isFailure) previewsFailed.value = true
            } finally {
                runningSyncs.update { it - 1 }
            }
        }
    }

    private val crawlGate = Semaphore(PREVIEW_CRAWL_CONCURRENCY)

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val refreshFailures = Channel<Unit>(Channel.CONFLATED)

    /** One signal per pull-to-refresh that failed while the screen shows what it had before. */
    val refreshFailed: Flow<Unit> = refreshFailures.receiveAsFlow()

    /**
     * Fetches one folder level from the server: the course's (or the personal
     * area's) top folders when [folderId] is null. False when that failed.
     */
    suspend fun syncLevel(courseId: String, folderId: String?): Boolean = suspendCatching {
        when {
            folderId != null -> fileRepository.syncFolder(folderId, courseId, orgId)
            courseId == PERSONAL_FILES_COURSE_ID -> fileRepository.syncUserRoot(orgId)
            else -> fileRepository.syncCourseRoot(courseId, orgId)
        }
    }.isSuccess

    /** The files being saved to Downloads; a save outlives the screen, so this does too. */
    internal val runningSaves = RunningKeys()

    /** Streams [file] into the stream [sink] opens; false on any failure. */
    suspend fun download(file: FileRef, sink: (String) -> OutputStream) = fileRepository.downloadContent(file, sink)

    private val runningUploads = MutableStateFlow(0)

    /** True while a file or a scan is on its way; a scan may join a running upload. */
    val uploading: StateFlow<Boolean> = runningUploads
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Set when an upload fails – the UI shows an alert and then clears it. Mirrors
     *  the iOS upload error alert (mapped reason). */
    private val _uploadError = MutableStateFlow(false)
    val uploadError: StateFlow<Boolean> = _uploadError.asStateFlow()
    fun clearUploadError() {
        _uploadError.value = false
    }

    /**
     * Uploads the picked document into [folderId]. Reading the document and
     * sending it both happen off the main thread inside the repository (data
     * layer); only the progress/error state is owned here. Tied to
     * [viewModelScope] rather than to composition lifetime.
     */
    fun uploadFromUri(
        uri: Uri,
        contentResolver: ContentResolver,
        folderId: String,
        courseId: String?,
    ) {
        viewModelScope.launch { upload(uri, contentResolver, folderId, courseId) }
    }

    /** Uploads the finished [scan] like [uploadFromUri]; the app's own copy goes afterwards. */
    fun uploadScan(scan: Uri, contentResolver: ContentResolver, folderId: String, courseId: String?) {
        viewModelScope.launch {
            upload(scan, contentResolver, folderId, courseId)
            suspendCatching { withContext(Dispatchers.IO) { contentResolver.delete(scan, null, null) } }
        }
    }

    private suspend fun upload(uri: Uri, contentResolver: ContentResolver, folderId: String, courseId: String?) {
        runningUploads.update { it + 1 }
        try {
            val ok = fileRepository.uploadFile(folderId, courseId, ContentUriDocument(contentResolver, uri), orgId)
            if (!ok) _uploadError.value = true
        } finally {
            runningUploads.update { it - 1 }
        }
    }

    /** Pull-to-refresh for the current folder level (course root when [folderId] is null). */
    fun refresh(courseId: String, folderId: String?) {
        viewModelScope.launch {
            _refreshing.value = true
            val ok = syncLevel(courseId, folderId)
            _refreshing.value = false
            if (!ok) refreshFailures.send(Unit)
        }
    }

    init {
        // Courses normally arrive with the first sync after sign-in; fetch them if that has not happened.
        viewModelScope.launch {
            val stored = suspendCatching { courseRepository.getAllCourses(orgId).first() }.getOrNull()
            if (stored?.isEmpty() == true) syncCourses(semesterIdToSync())
        }
    }
}

private const val PREVIEW_CRAWL_CONCURRENCY = 6
