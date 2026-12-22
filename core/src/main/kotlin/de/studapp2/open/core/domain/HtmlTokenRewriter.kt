// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * The single pass behind [HtmlBodySanitizer.sanitize]. It follows the
 * tag-open, tag-name and attribute states of the WHATWG tokenizer closely
 * enough that it splits a tag where a browser splits it, and it writes each
 * surviving tag back in one canonical form. Every index moves forward only,
 * so the work is linear in the input length.
 *
 * Same rules as the iOS `HtmlTokenRewriter`.
 */
internal class HtmlTokenRewriter(html: String) {
    private val chars: IntArray = html.codePoints().toArray()
    private var index = 0
    private val output = StringBuilder()

    fun rewrite(): String {
        while (index < chars.size) {
            val c = chars[index]
            if (c == '<'.code) {
                consumeMarkup()
            } else {
                // A NUL in text is replaced by the browser anyway; dropping it
                // keeps it out of every later string comparison.
                if (c != 0) output.appendCodePoint(c)
                index++
            }
        }
        return output.toString()
    }

    // Tag open

    private fun consumeMarkup() {
        val next = at(index + 1)
        when {
            next != null && isAsciiLetter(next) -> consumeTag(index + 1, isEndTag = false)
            next == '/'.code -> {
                val first = at(index + 2)
                if (first != null && isAsciiLetter(first)) {
                    consumeTag(index + 2, isEndTag = true)
                } else {
                    skipBogusComment(index + 2)
                }
            }
            next == '!'.code -> if (matches("<!--", index)) skipComment() else skipBogusComment(index + 2)
            next == '?'.code -> skipBogusComment(index + 1)
            else -> {
                // A `<` that opens no tag is text; escaped, so no later reader
                // (a regex in the app, a second sanitizer pass) sees a tag start.
                output.append("&lt;")
                index++
            }
        }
    }

    private fun skipComment() {
        var j = index + 4
        while (j < chars.size) {
            if (matches("-->", j)) {
                index = j + 3
                return
            }
            j++
        }
        index = chars.size
    }

    private fun skipBogusComment(start: Int) {
        var j = start
        while (j < chars.size && chars[j] != '>'.code) j++
        index = minOf(j + 1, chars.size)
    }

    // Tags

    private class Attribute(val name: String, val value: String?)

    private class Tail(val attributes: List<Attribute>, val selfClosing: Boolean, val end: Int?)

    private fun consumeTag(nameStart: Int, isEndTag: Boolean) {
        var cursor = nameStart
        while (cursor < chars.size && !endsName(chars[cursor])) cursor++
        val rawName = string(nameStart, cursor)
        val name = rawName.lowercase()
        val tail = readAttributes(cursor)
        // A tag still open at the end would be closed by the `>` of the page
        // the body is embedded in; nothing of it is kept.
        index = tail.end ?: chars.size
        when {
            tail.end == null -> Unit
            !isEndTag && name in DROPPED_WITH_CONTENT -> index = endTagStart(name, index) ?: chars.size
            isKept(name, rawName) -> {
                val attributes = if (isEndTag) emptyList() else tail.attributes
                write(rawName, attributes, isEndTag, tail.selfClosing)
            }
        }
    }

    private fun isKept(name: String, rawName: String): Boolean =
        name !in DROPPED_WITH_CONTENT && name !in DROPPED_TAGS && isValidName(rawName)

    /** Attributes of one tag up to its `>`; `end` is the index after the `>`, or null when the input ends first. */
    private fun readAttributes(start: Int): Tail {
        var cursor = start
        val attributes = ArrayList<Attribute>()
        var selfClosing = false
        while (cursor < chars.size) {
            val c = chars[cursor]
            when {
                isSpace(c) -> cursor++
                c == '/'.code -> {
                    cursor++
                    selfClosing = at(cursor) == '>'.code
                }
                c == '>'.code -> return Tail(attributes, selfClosing, cursor + 1)
                else -> {
                    selfClosing = false
                    val (attribute, next) = readAttribute(cursor)
                    attributes += attribute
                    cursor = next
                }
            }
        }
        return Tail(attributes, selfClosing, null)
    }

    /** Reads one attribute starting at [start] (a non-space, non-`/`, non-`>`); returns it and the index after it. */
    private fun readAttribute(start: Int): Pair<Attribute, Int> {
        // The first character belongs to the name even if it is `=` or a quote.
        var cursor = start + 1
        while (cursor < chars.size && !endsName(chars[cursor]) && chars[cursor] != '='.code) cursor++
        val name = string(start, cursor)
        val position = skipSpaces(cursor)
        if (position >= chars.size || chars[position] != '='.code) return Attribute(name, null) to position
        val (value, end) = readValue(skipSpaces(position + 1))
        return Attribute(name, value) to end
    }

    /** A quoted or unquoted attribute value starting at [start], and the index after it. */
    private fun readValue(start: Int): Pair<String, Int> {
        val quote = at(start)
        if (quote == '"'.code || quote == '\''.code) {
            var position = start + 1
            while (position < chars.size && chars[position] != quote) position++
            return string(start + 1, position) to minOf(position + 1, chars.size)
        }
        var position = start
        while (position < chars.size && !isSpace(chars[position]) && chars[position] != '>'.code) position++
        return string(start, position) to position
    }

    private fun write(rawName: String, attributes: List<Attribute>, isEndTag: Boolean, selfClosing: Boolean) {
        output.append(if (isEndTag) "</" else "<").append(rawName)
        for (attribute in attributes) {
            if (!isValidName(attribute.name) || attribute.name.lowercase().startsWith("on")) continue
            output.append(' ').append(attribute.name)
            attribute.value?.let { value ->
                val safe = if (isScriptUrl(value)) BLOCKED_VALUE else value
                output.append("=\"").append(escapeAttribute(safe)).append('"')
            }
        }
        if (selfClosing && !isEndTag) output.append('/')
        output.append('>')
    }

    /** Index of the `</name` that ends a raw-text element, or null. */
    private fun endTagStart(name: String, start: Int): Int? {
        val needle = "</$name".codePoints().toArray()
        var j = start
        while (j + needle.size <= chars.size) {
            if (matchesIgnoringCase(needle, j)) {
                val after = at(j + needle.size)
                if (after == null || endsName(after)) return j
            }
            j++
        }
        return null
    }

    // Helpers

    private fun at(position: Int): Int? = if (position < chars.size) chars[position] else null

    private fun skipSpaces(start: Int): Int {
        var j = start
        while (j < chars.size && isSpace(chars[j])) j++
        return j
    }

    private fun string(from: Int, to: Int): String = String(chars, from, to - from)

    private fun matches(literal: String, position: Int): Boolean {
        if (position + literal.length > chars.size) return false
        return literal.indices.all { chars[position + it] == literal[it].code }
    }

    private fun matchesIgnoringCase(needle: IntArray, position: Int): Boolean = needle.indices.all { offset ->
        val c = chars[position + offset]
        val folded = if (c in 'A'.code..'Z'.code) c + CASE_OFFSET else c
        folded == needle[offset]
    }

    companion object {
        /**
         * Elements a browser reads as raw text up to their end tag. They are
         * dropped together with that content: `<style>` carries CSS, `<iframe>`
         * and `<noscript>` would render a second document.
         */
        val DROPPED_WITH_CONTENT = setOf("script", "style", "iframe", "noscript", "noembed", "noframes")

        /** Elements dropped as tags; their content is ordinary markup and follows the same rules. */
        val DROPPED_TAGS = setOf("object", "embed", "form", "meta", "link", "base", "applet", "frame", "frameset")

        /** Written instead of an attribute value that carries a script URL. */
        const val BLOCKED_VALUE = "blocked:"

        private const val CASE_OFFSET = 32
        private const val MAX_NAMED_REFERENCE = 8
        private const val HEX = 16
        private const val DECIMAL = 10
        private const val MAX_CODE_POINT = 0x10FFFF
        private const val REPLACEMENT = 0xFFFD
        private const val BLANK_LIMIT = 0x20
        private const val ASCII_LIMIT = 0x80
        private val SURROGATES = 0xD800L..0xDFFFL

        private val NAMED_REFERENCES =
            mapOf("colon" to ':'.code, "tab" to '\t'.code, "newline" to '\n'.code, "sol" to '/'.code)

        /**
         * Whether [value] names a script-running URL once decoded the way a URL
         * parser sees it: character references resolved, every blank and control
         * character gone, case folded. `contains`, not `startsWith`, so
         * list-valued attributes (`srcset`, SVG `values`) are covered too.
         */
        fun isScriptUrl(value: String): Boolean {
            val folded = StringBuilder()
            decodeReferences(value).filter { it > BLANK_LIMIT }.forEach { folded.appendCodePoint(it) }
            val lowered = folded.toString().lowercase()
            return "javascript:" in lowered || "vbscript:" in lowered || "data:text/html" in lowered
        }

        /**
         * Resolves numeric references (`&#106;`, `&#x6A`, with or without `;`)
         * and the named ones that can spell a scheme (`&colon;`, `&tab;`,
         * `&newline;`, `&sol;`).
         */
        private fun decodeReferences(value: String): List<Int> {
            val chars = value.codePoints().toArray()
            val result = ArrayList<Int>(chars.size)
            var i = 0
            while (i < chars.size) {
                val reference = if (chars[i] == '&'.code) reference(chars, i) else null
                result += reference?.first ?: chars[i]
                i += reference?.second ?: 1
            }
            return result
        }

        /** A named reference that can spell a scheme, and its length, or null. */
        private fun namedReference(chars: IntArray, start: Int): Pair<Int, Int>? {
            var j = start + 1
            while (j < chars.size && j - start <= MAX_NAMED_REFERENCE && isAsciiLetter(chars[j])) j++
            if (j >= chars.size || chars[j] != ';'.code) return null
            val named = NAMED_REFERENCES[String(chars, start + 1, j - start - 1).lowercase()] ?: return null
            return named to j + 1 - start
        }

        /** The code point a reference at [start] stands for, and its length, or null. */
        private fun reference(chars: IntArray, start: Int): Pair<Int, Int>? =
            numericReference(chars, start) ?: namedReference(chars, start)

        private fun numericReference(chars: IntArray, start: Int): Pair<Int, Int>? {
            if (at(chars, start + 1) != '#'.code) return null
            val marker = at(chars, start + 2)
            val hex = marker == 'x'.code || marker == 'X'.code
            val digitsStart = start + if (hex) 3 else 2
            val (value, digitsEnd) = digits(chars, digitsStart, if (hex) HEX else DECIMAL)
            if (digitsEnd == digitsStart) return null
            val end = if (at(chars, digitsEnd) == ';'.code) digitsEnd + 1 else digitsEnd
            val valid = value in 0..MAX_CODE_POINT && value !in SURROGATES
            return (if (valid) value.toInt() else REPLACEMENT) to end - start
        }

        private fun at(chars: IntArray, position: Int): Int? = chars.getOrNull(position)

        /** The value of the ASCII digits from [start] in [radix], saturated, and the index after them. */
        private fun digits(chars: IntArray, start: Int, radix: Int): Pair<Long, Int> {
            var j = start
            var value = 0L
            while (j < chars.size && chars[j] < ASCII_LIMIT && Character.digit(chars[j], radix) >= 0) {
                // Saturate instead of overflowing; anything this large is no scheme letter.
                if (value <= MAX_CODE_POINT) value = value * radix + Character.digit(chars[j], radix)
                j++
            }
            return value to j
        }

        private fun escapeAttribute(value: String): String = buildString(value.length) {
            for (c in value) {
                when (c) {
                    '"' -> append("&quot;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    else -> append(c)
                }
            }
        }

        private fun isAsciiLetter(c: Int): Boolean = c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code

        private fun isSpace(c: Int): Boolean =
            c == ' '.code || c == '\t'.code || c == '\n'.code || c == '\r'.code || c == 0x0C

        private fun endsName(c: Int): Boolean = isSpace(c) || c == '/'.code || c == '>'.code

        /**
         * Names are written back only if they are plain ASCII identifiers; a
         * name holding quotes or `<` is garbage a browser would keep verbatim.
         */
        private fun isValidName(name: String): Boolean {
            val first = name.firstOrNull() ?: return false
            if (!(isAsciiLetter(first.code) || first == '_')) return false
            return name.all { isAsciiLetter(it.code) || it in '0'..'9' || it in "-_:." }
        }
    }
}
