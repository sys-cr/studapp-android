// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.studapp2.open.core.domain.FileRef
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.bottomBarInset
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.files.FileRefSaver
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.flow.Flow

/** Items shown per section in the overview (iOS shows the top 3 per section). */
private const val OVERVIEW_SECTION_LIMIT = 3

/** Cap for a single section's full chronological list (matches the iOS cap). */
private const val FULL_SECTION_LIMIT = 100

/** The four recent-files sections, mirroring the iOS RecentFilesSection set. */
private enum class RecentSection(val titleRes: Int) {
    Opened(R.string.files_section_opened),
    Provided(R.string.files_section_provided),
    Uploaded(R.string.files_section_uploaded),
    Personal(R.string.files_section_personal),
    ;

    fun files(viewModel: FilesViewModel, limit: Int): Flow<List<FileRef>> = when (this) {
        Opened -> viewModel.openedFiles(limit)
        Provided -> viewModel.providedFiles(limit)
        Uploaded -> viewModel.uploadedByMeFiles(limit)
        Personal -> viewModel.personalFiles(limit)
    }
}

/**
 * Recent-files overview reached from the Home recent-files widget – the Android
 * pendant to the iOS RecentFiles overview. Lists the most recently changed cached
 * files in four sections (opened / provided / uploaded-by-me / personal), each
 * cropped to the first few; tapping a section header drills into its full
 * chronological list. Tapping a row opens the file through the existing
 * download + preview flow reused from the folder browser.
 */
@Composable
fun RecentFilesScreen(
    viewModel: FilesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var selected by rememberSaveable { mutableStateOf<RecentSection?>(null) }
    val handler = rememberFileHandler(viewModel, snackbarHostState)
    var preview by rememberSaveable(stateSaver = FileRefSaver) { mutableStateOf<FileRef?>(null) }
    preview?.let { FilePreviewSheet(file = it, handler = handler, onDismiss = { preview = null }) }
    val onFile = FileCallbacks(onOpen = { preview = it }, onSave = { handler.save(it) })

    val section = selected
    StudAppPageBackground(modifier = modifier) {
        Box(Modifier.fillMaxSize()) {
            if (section == null) {
                BackHandler(onBack = onBack)
                RecentOverview(viewModel, onBack, { selected = it }, onFile)
            } else {
                BackHandler { selected = null }
                RecentSectionList(viewModel, section, { selected = null }, onFile)
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomBarInset()),
            )
        }
    }
}

/** Four capped sections with tappable headers that drill into the full list. */
@Composable
private fun RecentOverview(
    viewModel: FilesViewModel,
    onBack: () -> Unit,
    onOpenSection: (RecentSection) -> Unit,
    onFile: FileCallbacks,
) {
    // The flows are remembered per section – rebuilding them on every
    // recomposition would restart the underlying queries each time.
    val opened by remember(viewModel) { RecentSection.Opened.files(viewModel, OVERVIEW_SECTION_LIMIT) }
        .collectAsStateWithLifecycle(emptyList())
    val provided by remember(viewModel) { RecentSection.Provided.files(viewModel, OVERVIEW_SECTION_LIMIT) }
        .collectAsStateWithLifecycle(emptyList())
    val uploaded by remember(viewModel) { RecentSection.Uploaded.files(viewModel, OVERVIEW_SECTION_LIMIT) }
        .collectAsStateWithLifecycle(emptyList())
    val personal by remember(viewModel) { RecentSection.Personal.files(viewModel, OVERVIEW_SECTION_LIMIT) }
        .collectAsStateWithLifecycle(emptyList())
    val sections = listOf(
        RecentSection.Opened to opened,
        RecentSection.Provided to provided,
        RecentSection.Uploaded to uploaded,
        RecentSection.Personal to personal,
    ).filter { it.second.isNotEmpty() }

    Column(Modifier.fillMaxSize()) {
        StudAppBackButton(
            title = stringResource(R.string.files_recent_title),
            contentDescription = stringResource(R.string.files_back),
            onClick = onBack,
            modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
        )
        if (sections.isEmpty()) {
            StudAppEmptyState(
                icon = Icons.Default.Description,
                title = stringResource(R.string.files_recent_empty_title),
                description = stringResource(R.string.files_recent_empty_desc),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
                sections.forEach { (sec, files) ->
                    item(key = "h-${sec.name}") {
                        SectionHeader(title = stringResource(sec.titleRes), onClick = { onOpenSection(sec) })
                    }
                    items(files, key = { "${sec.name}-${it.id}" }) { file ->
                        RecentFileCard(file, onFile)
                    }
                }
            }
        }
    }
}

/** The full chronological list of a single section (up to [FULL_SECTION_LIMIT]). */
@Composable
private fun RecentSectionList(
    viewModel: FilesViewModel,
    section: RecentSection,
    onBack: () -> Unit,
    onFile: FileCallbacks,
) {
    val files by remember(viewModel, section) { section.files(viewModel, FULL_SECTION_LIMIT) }
        .collectAsStateWithLifecycle(emptyList())
    Column(Modifier.fillMaxSize()) {
        StudAppBackButton(
            title = stringResource(section.titleRes),
            contentDescription = stringResource(R.string.files_back),
            onClick = onBack,
            modifier = Modifier.padding(horizontal = Spacing.s, vertical = Spacing.xs),
        )
        if (files.isEmpty()) {
            StudAppEmptyState(
                icon = Icons.Default.Description,
                title = stringResource(R.string.files_recent_empty_title),
                description = stringResource(R.string.files_recent_empty_desc),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = bottomBarPadding()) {
                items(files, key = { it.id }) { file ->
                    RecentFileCard(file, onFile)
                }
            }
        }
    }
}

/** Tappable section header (title + chevron) that opens the full section list. */
@Composable
private fun SectionHeader(title: String, onClick: () -> Unit) {
    val colors = studAppColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = title, role = Role.Button, onClick = onClick)
            .padding(start = Spacing.l, end = Spacing.l, top = Spacing.m, bottom = Spacing.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
        )
    }
}

/** What a tap and the save action on a recent file do. */
private data class FileCallbacks(val onOpen: (FileRef) -> Unit, val onSave: (FileRef) -> Unit)

/** A recent file as the same card the folder browser shows, with its upload time. */
@Composable
private fun RecentFileCard(file: FileRef, callbacks: FileCallbacks) {
    FileCard(
        file = file,
        showDate = true,
        onOpen = { callbacks.onOpen(file) },
        onSave = { callbacks.onSave(file) },
        modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.xs),
    )
}
