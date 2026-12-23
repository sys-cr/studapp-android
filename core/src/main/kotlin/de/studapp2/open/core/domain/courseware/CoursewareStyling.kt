// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

/**
 * The colours of Stud.IP's Courseware, by class name, as the web's colour
 * picker lists them (`mixins/courseware/colors.js`), plus the names older
 * Courseware versions stored. Colours leave the domain only as `#rrggbb`;
 * anything else falls back to the block's default, so the views never parse
 * CSS. Same table as the iOS `CoursewarePalette`.
 */
object CoursewarePalette {
    /** Blue of Stud.IP, the default of most blocks. */
    const val STUDIP_BLUE = "#28497c"

    private val COLORS = mapOf(
        "black" to "#000000",
        "white" to "#ffffff",
        "studip-blue" to "#28497c",
        "studip-lightblue" to "#e7ebf1",
        "studip-red" to "#d60000",
        "studip-green" to "#008512",
        "studip-yellow" to "#ffbd33",
        "studip-gray" to "#636a71",
        "charcoal" to "#3c454e",
        "royal-purple" to "#8656a2",
        "iguana-green" to "#66b570",
        "queen-blue" to "#536d96",
        "verdigris" to "#41afaa",
        "mulberry" to "#bf5796",
        "pumpkin" to "#f26e00",
        "sunglow" to "#ffca5c",
        "apple-green" to "#8bbd40",
    )

    private val LEGACY = mapOf(
        "blue" to "studip-blue",
        "lightblue" to "studip-lightblue",
        "red" to "studip-red",
        "green" to "studip-green",
        "yellow" to "studip-yellow",
        "grey" to "studip-gray",
        "gray" to "studip-gray",
        "studip-grey" to "studip-gray",
    )

    private val HEX = Regex("#([0-9a-f]{3}|[0-9a-f]{6})")

    /** The hex value of a class name, or null for an unknown one. */
    fun named(name: String?): String? {
        val key = name?.trim()?.lowercase() ?: return null
        return COLORS[key] ?: LEGACY[key]?.let(COLORS::get)
    }

    /** [value] as lower-case `#rrggbb` when it is a hex colour (`#rgb` is expanded), otherwise null. */
    fun hex(value: String?): String? {
        val lowered = value?.trim()?.lowercase()?.takeIf(HEX::matches) ?: return null
        return if (lowered.length == 4) "#" + lowered.drop(1).map { "$it$it" }.joinToString("") else lowered
    }
}

/** Layout of title, subtitles and icon of an eye catcher (`headline`). */
enum class HeadlineStyle(val key: String) {
    Heavy("heavy"),
    Ribbon("ribbon"),
    Vertical("vertical"),
    BigIconTop("bigicon_top"),
    BigIconBefore("bigicon_before"),
    IconTopLines("icon_top_lines"),
    SkewText("skew_text"),
    ;

    companion object {
        fun of(key: String?): HeadlineStyle = entries.firstOrNull { it.key == key } ?: BigIconBefore
    }
}

/** How much room an eye catcher takes. */
enum class HeadlineHeight(val key: String) {
    Full("full"),
    Half("half"),
    Quarter("quarter"),
    ;

    companion object {
        fun of(key: String?): HeadlineHeight = entries.firstOrNull { it.key == key } ?: Half
    }
}

/** What lies behind an eye catcher's text. */
sealed interface HeadlineBackground {
    /** A solid colour (`#rrggbb`). */
    data class Solid(val color: String) : HeadlineBackground

    /** One of Courseware's named gradients (`color-blue`, `paper`, …). */
    data class Gradient(val name: String) : HeadlineBackground

    /** A picture from Stud.IP's file store; [fallback] shows until it has loaded and when it cannot be shown. */
    data class Picture(val fileId: String, val fallback: String) : HeadlineBackground
}

/** What each timeline entry's heading shows. */
enum class TimelineDateFormat(val key: String) {
    Year("year"),
    Date("date"),
    Time("time"),
    DateTime("datetime"),

    /** The heading shows the title instead. */
    None("none"),
    ;

    companion object {
        fun of(key: String?): TimelineDateFormat = entries.firstOrNull { it.key == key } ?: Date
    }
}

/** Typeface of a typewriter block. */
enum class TypewriterFont(val key: String) {
    Standard("font-default"),
    Typewriter("font-typewriter"),
    Trebuchet("font-trebuchet"),
    Tahoma("font-tahoma"),
    Georgia("font-georgia"),
    Narrow("font-narrow"),
    ;

    companion object {
        fun of(key: String?): TypewriterFont = entries.firstOrNull { it.key == key } ?: Standard

        /** Delay per character for the speeds slow, normal, fast, very fast. */
        val DELAYS = listOf(200, 100, 50, 25)

        /** Text sizes for `size-default`, `size-tall`, `size-grande`, `size-huge`. */
        val SCALES = mapOf("size-default" to 1f, "size-tall" to 1.25f, "size-grande" to 1.5f, "size-huge" to 2f)
    }
}

/** A Stud.IP icon name: letters, digits, `-` and `_` only; anything else is no icon. */
object CoursewareIcon {
    private val NAME = Regex("[a-z0-9_-]{1,60}")

    fun name(value: String?): String = value?.trim()?.takeIf(NAME::matches).orEmpty()
}
