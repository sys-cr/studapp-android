// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.snapshots

import android.app.Application
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import coil.Coil
import coil.ImageLoader
import coil.decode.DataSource
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import de.studapp2.open.core.domain.CatalogueNode
import de.studapp2.open.core.domain.CourseMember
import de.studapp2.open.feature.catalogue.CatalogueActions
import de.studapp2.open.feature.catalogue.CatalogueContent
import de.studapp2.open.feature.catalogue.CatalogueCourseDetailScreen
import de.studapp2.open.feature.catalogue.CatalogueSearch
import de.studapp2.open.feature.catalogue.CatalogueSemesters
import de.studapp2.open.feature.catalogue.CatalogueState
import de.studapp2.open.feature.catalogue.CatalogueTree
import de.studapp2.open.feature.catalogue.CatalogueViewModel.SearchUiState
import de.studapp2.open.feature.courses.CourseLecturerNames
import de.studapp2.open.feature.courses.CourseParticipantsSection
import de.studapp2.open.feature.courses.CoursesUiState
import de.studapp2.open.feature.courses.CoursesViewModel.MembersState
import de.studapp2.open.feature.courses.MyCoursesContent
import de.studapp2.open.feature.courses.ParticipantsSectionActions
import de.studapp2.open.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** States of the course list, the participants card and the catalogue beside the tab root. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class CoursesSnapshotTest {

    @Test
    fun empty() = snapshotMatrix("courses_empty") { list(CoursesUiState.Loaded(emptyList())) }

    @Test
    fun searchingLecturers() = snapshotMatrix("courses_searching_lecturers") {
        // The endless spinner draws a still frame only in inspection mode.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            list(
                CoursesUiState.Loaded(SnapshotFixtures.courses),
                query = "Turing",
                lecturerNames = CourseLecturerNames(isLoading = true),
            )
        }
    }

    @Test
    fun searchWithoutMatch() = snapshotMatrix("courses_search_empty") {
        list(CoursesUiState.Loaded(SnapshotFixtures.courses), query = "Quantum")
    }

    @Test
    fun catalogueSearching() = snapshotMatrix("catalogue_searching") {
        // The endless spinner draws a still frame only in inspection mode.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            catalogue(query = "Alg", search = CatalogueSearch(SearchUiState.Idle, true))
        }
    }

    @Test
    fun withPictures() {
        // A course picture stands in for the monogram; the image loader serves
        // a plain tone so the snapshot needs no network.
        val context = RuntimeEnvironment.getApplication()
        Coil.setImageLoader(
            ImageLoader.Builder(context)
                .dispatcher(Dispatchers.Main.immediate)
                .components { add(SolidPicture) }
                .build(),
        )
        try {
            snapshotMatrix("courses_pictures") {
                list(
                    CoursesUiState.Loaded(
                        SnapshotFixtures.courses.mapIndexed { index, course ->
                            if (index == 0) course.copy(avatarUrl = "https://example.org/course.png") else course
                        },
                    ),
                )
            }
        } finally {
            Coil.reset()
        }
    }

    @Test
    fun error() = snapshotMatrix("courses_error") { list(CoursesUiState.Error) }

    @Test
    fun participants() = snapshotMatrix("course_participants") {
        participants(MembersState.Loaded(members))
    }

    @Test
    fun participantsEmpty() = snapshotMatrix("course_participants_empty") {
        participants(MembersState.Loaded(emptyList()))
    }

    @Test
    fun participantsError() = snapshotMatrix("course_participants_error") { participants(MembersState.Error) }

    @Test
    fun catalogueBrowse() = snapshotMatrix("catalogue_browse") {
        catalogue(
            tree = CatalogueTree(
                path = listOf(CatalogueNode("f", "Faculty of Computer Science", hasChildren = true)),
                nodes = listOf(
                    CatalogueNode("i1", "Institute of Software Engineering", hasChildren = true),
                    CatalogueNode("i2", "Bachelor Computer Science", hasChildren = false),
                ),
                courses = SnapshotFixtures.courses.take(1),
                loading = false,
                error = false,
            ),
        )
    }

    @Test
    fun catalogueResults() = snapshotMatrix("catalogue_results") {
        catalogue(query = "Alg", search = CatalogueSearch(SearchUiState.Results(SnapshotFixtures.courses), false))
    }

    @Test
    fun catalogueNoMatch() = snapshotMatrix("catalogue_search_empty") {
        catalogue(query = "Quantum", search = CatalogueSearch(SearchUiState.Empty, false))
    }

    @Test
    fun catalogueError() = snapshotMatrix("catalogue_error") {
        catalogue(tree = CatalogueTree(emptyList(), emptyList(), emptyList(), loading = false, error = true))
    }

    @Test
    fun catalogueDetail() = snapshotMatrix("catalogue_detail") {
        CatalogueCourseDetailScreen(
            course = SnapshotFixtures.courses.first().copy(
                number = "INF-101",
                description = "Sorting, searching and graphs.",
            ),
            onBack = {},
            onOpenInStudIp = {},
            semesterTitle = SnapshotFixtures.semester.title,
        )
    }

    @Composable
    private fun catalogue(
        query: String = "",
        search: CatalogueSearch = CatalogueSearch(SearchUiState.Idle, false),
        tree: CatalogueTree = CatalogueTree(emptyList(), emptyList(), emptyList(), loading = false, error = false),
    ) {
        CatalogueContent(
            state = CatalogueState(
                semesters = CatalogueSemesters(
                    all = listOf(SnapshotFixtures.semester),
                    selectedId = SnapshotFixtures.semester.id,
                    selectedTitle = SnapshotFixtures.semester.title,
                ),
                query = query,
                search = search,
                tree = tree,
            ),
            actions = CatalogueActions(),
        )
    }

    @Composable
    private fun list(
        state: CoursesUiState,
        query: String = "",
        lecturerNames: CourseLecturerNames = CourseLecturerNames(),
    ) {
        MyCoursesContent(
            state = state,
            semesters = listOf(SnapshotFixtures.semester),
            selectedSemester = SnapshotFixtures.semester,
            onSemesterSelect = {},
            onRefresh = {},
            onCourseClick = {},
            initialQuery = query,
            lecturerNames = lecturerNames,
        )
    }

    @Composable
    private fun participants(state: MembersState) {
        CourseParticipantsSection(
            state = state,
            actions = ParticipantsSectionActions(onMessageMember = {}, onMessageAll = {}),
            initiallyExpanded = true,
            modifier = Modifier.padding(Spacing.l),
        )
    }

    private val members = listOf(
        CourseMember(id = "u1", name = "Prof. Dr. Ada Lovelace", permission = "dozent"),
        CourseMember(id = "u2", name = "Alan Turing", permission = "tutor"),
        CourseMember(id = "u3", name = "Grace Hopper", permission = "autor"),
        CourseMember(id = "u4", name = "Katherine Johnson", permission = "user"),
    )

    /** Answers every image request with one solid tone. */
    private object SolidPicture : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult = SuccessResult(
            drawable = ColorDrawable(0xFF2E7D6B.toInt()),
            request = chain.request,
            dataSource = DataSource.MEMORY,
        )
    }
}
