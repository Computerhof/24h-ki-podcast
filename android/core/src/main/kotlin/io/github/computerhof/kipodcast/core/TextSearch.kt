package io.github.computerhof.kipodcast.core

import java.text.Normalizer
import java.util.Locale

/**
 * Akzent- und umlauttolerante Suche, gleich wie im Web-Player:
 * Kleinbuchstaben, Akzente/Umlautpunkte entfernt, „ß“ wird „ss“.
 */
object TextSearch {
    private val combiningMarks = Regex("[\\u0300-\\u036f]")
    private val whitespace = Regex("\\s+")

    /** Kürzeste Länge, ab der ein Suchwort hervorgehoben wird. */
    const val MIN_HIGHLIGHT_LENGTH = 2

    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .replace("ß", "ss")

    /** Zerlegt eine Sucheingabe in normalisierte Wörter. */
    fun tokens(query: String): List<String> =
        normalize(query).split(whitespace).filter { it.isNotEmpty() }

    /** Alle Suchwörter müssen im (bereits normalisierten) Text vorkommen. */
    fun matches(normalizedHaystack: String, tokens: List<String>): Boolean =
        tokens.all { normalizedHaystack.contains(it) }

    /**
     * Normalisiert zeichenweise und merkt sich zu jedem Zeichen des Ergebnisses die Position im
     * Original. So lassen sich Treffer im normalisierten Text auf den Originaltext zurückrechnen
     * (z. B. „strasse“ trifft „Straße“).
     */
    internal fun normalizeWithMap(source: String): Pair<String, IntArray> {
        val out = StringBuilder(source.length + 8)
        var map = IntArray(source.length + 8)
        for (i in source.indices) {
            val c = source[i]
            val piece = if (c.code < 0x80) c.lowercaseChar().toString() else normalize(c.toString())
            for (ch in piece) {
                if (out.length == map.size) map = map.copyOf(map.size * 2)
                map[out.length] = i
                out.append(ch)
            }
        }
        return out.toString() to map.copyOf(out.length)
    }

    /** Bereiche im Originaltext, die zu einem der Suchwörter passen (zusammengefasst, aufsteigend). */
    fun highlightRanges(source: String, tokens: List<String>): List<IntRange> {
        val usable = tokens.filter { it.length >= MIN_HIGHLIGHT_LENGTH }
        if (source.isEmpty() || usable.isEmpty()) return emptyList()
        val (normalized, map) = normalizeWithMap(source)
        val marked = BooleanArray(source.length)
        var any = false
        for (token in usable) {
            var at = normalized.indexOf(token)
            while (at >= 0) {
                for (j in at until at + token.length) marked[map[j]] = true
                any = true
                at = normalized.indexOf(token, at + token.length)
            }
        }
        if (!any) return emptyList()
        val ranges = ArrayList<IntRange>()
        var start = -1
        for (i in marked.indices) {
            if (marked[i] && start < 0) start = i
            if (!marked[i] && start >= 0) {
                ranges += start until i
                start = -1
            }
        }
        if (start >= 0) ranges += start until marked.size
        return ranges
    }

    /** Textausschnitt rund um den ersten Treffer, mit Bereichen zum Hervorheben. */
    data class Snippet(
        val text: String,
        val highlights: List<IntRange>,
        val leadingEllipsis: Boolean,
        val trailingEllipsis: Boolean,
    )

    fun snippet(source: String, tokens: List<String>, before: Int = 60, after: Int = 100): Snippet? {
        if (source.isEmpty() || tokens.isEmpty()) return null
        val (normalized, map) = normalizeWithMap(source)
        var hit = -1
        for (token in tokens) {
            hit = normalized.indexOf(token)
            if (hit >= 0) break
        }
        if (hit < 0) return null
        val at = map[hit]
        val from = maxOf(0, at - before)
        val to = minOf(source.length, at + after)
        val text = source.substring(from, to)
        return Snippet(text, highlightRanges(text, tokens), from > 0, to < source.length)
    }
}
