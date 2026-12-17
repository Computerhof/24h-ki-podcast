package io.github.computerhof.kipodcast.core

/** Aufbereitung des Skripts für das synchrone Mitlesen. */
object Transcript {
    /** Ein Satz innerhalb eines Absatzes; [cue] ist die laufende Nummer der Sätze mit Zeit, sonst -1. */
    data class Part(val cue: Int, val start: Double?, val range: IntRange)

    sealed interface Row {
        data class Heading(val title: String) : Row

        /** Ein Absatz als fortlaufender Text; [parts] beschreibt, welcher Bereich zu welchem Satz gehört. */
        data class Paragraph(val text: String, val parts: List<Part>) : Row {
            val firstCue: Int get() = parts.firstOrNull { it.cue >= 0 }?.cue ?: -1
            val lastCue: Int get() = parts.lastOrNull { it.cue >= 0 }?.cue ?: -1
        }
    }

    data class Document(val rows: List<Row>, val cues: List<Double>) {
        /** Hat das Skript Satz-Zeiten? Ohne sie gibt es kein Mitlaufen. */
        val isSynced: Boolean get() = cues.isNotEmpty()

        /** Zeile, in der der Satz mit der Nummer [cue] steht, oder -1. */
        fun rowOfCue(cue: Int): Int {
            if (cue < 0) return -1
            return rows.indexOfFirst { it is Row.Paragraph && cue in it.firstCue..it.lastCue && it.firstCue >= 0 }
        }
    }

    fun build(details: EpisodeDetails): Document {
        val rows = ArrayList<Row>()
        val cues = ArrayList<Double>()
        for (chapter in details.script) {
            if (chapter.title.isNotBlank()) rows += Row.Heading(chapter.title)
            for (paragraph in chapter.paragraphs) {
                val text = StringBuilder()
                val parts = ArrayList<Part>()
                for (sentence in paragraph) {
                    if (text.isNotEmpty()) text.append(' ')
                    val from = text.length
                    text.append(sentence.text)
                    val cue = if (sentence.start != null) {
                        cues += sentence.start
                        cues.lastIndex
                    } else {
                        -1
                    }
                    parts += Part(cue, sentence.start, from until text.length)
                }
                if (text.isNotEmpty()) rows += Row.Paragraph(text.toString(), parts)
            }
        }
        return Document(rows, cues)
    }

    /** Nummer des Satzes, der zur Zeit [position] gesprochen wird, oder -1 vor dem ersten Satz. */
    fun cueIndexAt(cues: List<Double>, position: Double): Int {
        var lo = 0
        var hi = cues.lastIndex
        var result = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid] <= position + 0.05) {
                result = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return result
    }

    /** Treffer einer Suche im Skript. */
    data class Match(val row: Int, val ranges: List<IntRange>)

    /** Sucht den ganzen Suchbegriff (akzent-/umlauttolerant) in allen Absätzen. */
    fun search(document: Document, query: String): List<Match> {
        val needle = TextSearch.normalize(query.trim())
        if (needle.length < TextSearch.MIN_HIGHLIGHT_LENGTH) return emptyList()
        val tokens = listOf(needle)
        val matches = ArrayList<Match>()
        document.rows.forEachIndexed { index, row ->
            if (row is Row.Paragraph) {
                val ranges = TextSearch.highlightRanges(row.text, tokens)
                if (ranges.isNotEmpty()) matches += Match(index, ranges)
            }
        }
        return matches
    }
}
