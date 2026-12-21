// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

/**
 * A learning unit of a course (`courseware-units`) with what the app shows of
 * its root page. Stud.IP lists only the units the person may read.
 *
 * @property rootId The unit's root page; a validated element id.
 * @property title Title of the root page.
 * @property description `payload.description` of the root page, plain text, or null.
 * @property sequentialProgression Pages unlock one after another (`config.sequential_progression`).
 * @property rootCanVisit Whether the root page may be opened (`can-visit`).
 */
data class CoursewareUnit(
    val id: String,
    val position: Int,
    val rootId: String,
    val title: String,
    val description: String?,
    val sequentialProgression: Boolean,
    val rootCanVisit: Boolean,
)

/** What a page is for; tasks are handed to the web in this version. */
enum class CoursewarePurpose {
    Content,
    Task,
    Other,
}

/**
 * One page of the tree (`courseware-structural-elements`), without content.
 *
 * @property parentId The parent page, null for the unit's root.
 * @property canVisit False for pages the lecturers have locked (`can-visit`).
 */
data class CoursewareElement(
    val id: String,
    val title: String,
    val position: Int,
    val parentId: String?,
    val canVisit: Boolean,
    val purpose: CoursewarePurpose,
    val isLink: Boolean,
)

/** How a section lays out its groups of blocks. */
enum class CoursewareLayout {
    List,
    Accordion,
    Tabs,
}

/** A group of blocks inside a section; [name] is empty for a plain list. */
data class CoursewareSection(val name: String, val blocks: List<CoursewareBlock>)

/** A section of a page (`courseware-containers`). */
data class CoursewareContainer(
    val id: String,
    val position: Int,
    val layout: CoursewareLayout,
    val sections: List<CoursewareSection>,
)

/**
 * A page with its content.
 *
 * @property omittedBlocks Blocks beyond [CoursewareDecoder.MAX_BLOCKS_PER_PAGE]
 *   that are not shown; the page then ends with a jump to the web.
 */
data class CoursewarePage(
    val element: CoursewareElement,
    val containers: List<CoursewareContainer>,
    val omittedBlocks: Int = 0,
) {
    /** Every shown block, in reading order. */
    val blocks: List<CoursewareBlock> get() = containers.flatMap { c -> c.sections.flatMap { it.blocks } }
}

/** A file listed in a folder block. */
data class CoursewareFolderFile(val id: String, val name: String, val mimeType: String?, val size: Long?)

/** One entry of a timeline block, all plain text. */
data class CoursewareTimelineItem(val date: String, val time: String, val title: String, val description: String)

/** The file blocks the app opens itself. */
enum class CoursewareFileKind {
    Document,
    Download,
    Audio,
    Video,
}

/** The blocks that are only a link the person opens in the browser. */
enum class CoursewareWebKind {
    Link,
    Audio,
    Video,
    Embed,
    Iframe,
}

/**
 * One block of a page, decoded into what the app shows. Ids in here are
 * validated; a payload the app cannot use safely became [Unsupported].
 */
sealed interface CoursewareBlock {
    val id: String

    /** `block-type` as the instance named it; only this goes into a log. */
    val type: String

    /** `title` of the block (its type name in the editor's language). */
    val title: String

    /** `text`: HTML, sanitised by the instance and again by the app. */
    data class Text(override val id: String, override val title: String, val html: String) : CoursewareBlock {
        override val type: String get() = "text"
    }

    /** `headline` without colours, icon and background. */
    data class Headline(
        override val id: String,
        override val title: String,
        val heading: String,
        val subtitle: String,
        val secondSubtitle: String,
    ) : CoursewareBlock {
        override val type: String get() = "headline"
    }

    /** A link to another page of the same unit. */
    data class InternalLink(
        override val id: String,
        override val title: String,
        val label: String,
        val targetId: String,
    ) : CoursewareBlock {
        override val type: String get() = "link"
    }

    /** A web address the person may open in the browser (never loaded by the app). */
    data class WebLink(
        override val id: String,
        override val type: String,
        override val title: String,
        val kind: CoursewareWebKind,
        val label: String,
        val url: String,
        val provider: String? = null,
    ) : CoursewareBlock

    /** A Stud.IP file: document, download, audio or video. */
    data class File(
        override val id: String,
        override val type: String,
        override val title: String,
        val kind: CoursewareFileKind,
        val label: String,
        val info: String,
        val fileId: String,
    ) : CoursewareBlock

    /** `key-point`: a short note. */
    data class KeyPoint(override val id: String, override val title: String, val text: String) : CoursewareBlock {
        override val type: String get() = "key-point"
    }

    /** `code`: source text, no colours. */
    data class Code(
        override val id: String,
        override val title: String,
        val content: String,
        val language: String,
    ) : CoursewareBlock {
        override val type: String get() = "code"
    }

    /** `date`: a point in time, as a date or as a static countdown. */
    data class Date(
        override val id: String,
        override val title: String,
        val epochMillis: Long,
        val countdown: Boolean,
    ) : CoursewareBlock {
        override val type: String get() = "date"
    }

    /** `typewriter`: plain text without the typing effect. */
    data class Typewriter(override val id: String, override val title: String, val text: String) : CoursewareBlock {
        override val type: String get() = "typewriter"
    }

    /** `table-of-contents`: the subpages of the current page, from the loaded tree. */
    data class TableOfContents(
        override val id: String,
        override val title: String,
        val heading: String,
    ) : CoursewareBlock {
        override val type: String get() = "table-of-contents"
    }

    /** `timeline` in its configured order. */
    data class Timeline(
        override val id: String,
        override val title: String,
        val items: List<CoursewareTimelineItem>,
    ) : CoursewareBlock {
        override val type: String get() = "timeline"
    }

    /** `folder`: the files the instance listed with the block. */
    data class Folder(
        override val id: String,
        override val title: String,
        val heading: String,
        val files: List<CoursewareFolderFile>,
    ) : CoursewareBlock {
        override val type: String get() = "folder"
    }

    /** `confirm`: the text; confirming is a write and happens in the browser. */
    data class Confirm(override val id: String, override val title: String, val text: String) : CoursewareBlock {
        override val type: String get() = "confirm"
    }

    /** `blubber`: the chat thread it points at, if the id is usable. */
    data class Blubber(override val id: String, override val title: String, val threadId: String?) : CoursewareBlock {
        override val type: String get() = "blubber"
    }

    /** Everything else: a row that opens the page in the browser. */
    data class Unsupported(
        override val id: String,
        override val type: String,
        override val title: String,
    ) : CoursewareBlock
}
