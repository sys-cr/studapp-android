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

/** How much of the page's width a section takes (`payload.colspan`). */
enum class CoursewareWidth(val key: String) {
    Full("full"),

    /** Half the width; two in a row sit side by side. */
    Half("half"),

    /** Half the width, centred. */
    HalfCenter("half-center"),
    ;

    companion object {
        fun of(key: String?): CoursewareWidth = entries.firstOrNull { it.key == key } ?: Full
    }
}

/** A section of a page (`courseware-containers`). */
data class CoursewareContainer(
    val id: String,
    val position: Int,
    val layout: CoursewareLayout,
    val sections: List<CoursewareSection>,
    val width: CoursewareWidth = CoursewareWidth.Full,
) {
    companion object {
        /**
         * Containers in rows as a wide screen lays them out: two consecutive
         * half-width containers share a row, every other container has its own.
         */
        fun rows(containers: List<CoursewareContainer>): List<List<CoursewareContainer>> {
            val rows = mutableListOf<MutableList<CoursewareContainer>>()
            containers.forEach { container ->
                val last = rows.lastOrNull()
                val pairs = container.width == CoursewareWidth.Half &&
                    last?.size == 1 &&
                    last.single().width == CoursewareWidth.Half
                if (pairs) last.add(container) else rows += mutableListOf(container)
            }
            return rows
        }
    }
}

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

/** One entry of a timeline block, all plain text; [color] is `#rrggbb`, [icon] a Stud.IP icon name or empty. */
data class CoursewareTimelineItem(
    val date: String,
    val time: String,
    val title: String,
    val description: String,
    val color: String = CoursewarePalette.STUDIP_BLUE,
    val icon: String = "",
)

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

    /** `headline`, the eye catcher: title on a coloured, gradient or picture background; colours are `#rrggbb`. */
    data class Headline(
        override val id: String,
        override val title: String,
        val heading: String,
        val subtitle: String,
        val secondSubtitle: String,
        val style: HeadlineStyle = HeadlineStyle.BigIconBefore,
        val height: HeadlineHeight = HeadlineHeight.Half,
        val background: HeadlineBackground = HeadlineBackground.Solid(CoursewarePalette.STUDIP_BLUE),
        val textColor: String = "#ffffff",
        val textBackgroundColor: String = "#000000",
        val icon: String = "",
    ) : CoursewareBlock {
        override val type: String get() = "headline"

        /** Whether the style shows the icon. */
        val showsIcon: Boolean
            get() = icon.isNotEmpty() &&
                style in setOf(HeadlineStyle.BigIconTop, HeadlineStyle.BigIconBefore, HeadlineStyle.IconTopLines)

        /** Whether the style shows the subtitle. */
        val showsSubtitle: Boolean get() = style != HeadlineStyle.BigIconBefore && subtitle.isNotEmpty()

        /** Whether the style shows the second subtitle. */
        val showsSecondSubtitle: Boolean get() = style == HeadlineStyle.SkewText && secondSubtitle.isNotEmpty()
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

    /** `key-point`: a short note with an icon in a colour (`#rrggbb`). */
    data class KeyPoint(
        override val id: String,
        override val title: String,
        val text: String,
        val icon: String = "",
        val color: String = CoursewarePalette.STUDIP_BLUE,
    ) : CoursewareBlock {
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

    /** `typewriter`: text that types itself, in the author's typeface and size. */
    data class Typewriter(
        override val id: String,
        override val title: String,
        val text: String,
        val font: TypewriterFont = TypewriterFont.Standard,
        val scale: Float = 1f,
        val characterDelayMillis: Int = 100,
    ) : CoursewareBlock {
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
        val dateFormat: TimelineDateFormat = TimelineDateFormat.Date,
    ) : CoursewareBlock {
        override val type: String get() = "timeline"
    }

    /** `chart`: values with labels and colours, drawn by [kind]. */
    data class Chart(
        override val id: String,
        override val title: String,
        val heading: String,
        val kind: ChartKind,
        val entries: List<ChartEntry>,
    ) : CoursewareBlock {
        override val type: String get() = "chart"
    }

    /** `gallery`: the pictures of a folder, as a grid or a carousel. */
    data class Gallery(
        override val id: String,
        override val title: String,
        val grid: Boolean,
        val pictures: List<GalleryPicture>,
        val showsNames: Boolean = false,
        val showsDescriptions: Boolean = false,
    ) : CoursewareBlock {
        override val type: String get() = "gallery"
    }

    /** `dialog-cards`: cards to turn over. */
    data class DialogCards(
        override val id: String,
        override val title: String,
        val cards: List<DialogCard>,
    ) : CoursewareBlock {
        override val type: String get() = "dialog-cards"
    }

    /** `before-after` with both pictures in the file store (file-ref ids). */
    data class Comparison(
        override val id: String,
        override val title: String,
        val before: String,
        val after: String,
    ) : CoursewareBlock {
        override val type: String get() = "before-after"
    }

    /** `image-map`: a picture (file-ref id) with areas that lead somewhere. */
    data class ImageMap(
        override val id: String,
        override val title: String,
        val image: String,
        val areas: List<ImageMapArea>,
    ) : CoursewareBlock {
        override val type: String get() = "image-map"
    }

    /** `canvas`: drawing happens in the web; the app shows the title and background picture. */
    data class Canvas(
        override val id: String,
        override val title: String,
        val heading: String,
        val image: String?,
    ) : CoursewareBlock {
        override val type: String get() = "canvas"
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
