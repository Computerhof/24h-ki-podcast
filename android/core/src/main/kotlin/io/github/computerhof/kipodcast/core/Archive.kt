package io.github.computerhof.kipodcast.core

enum class ArchiveFilter { ALL, NEW, STARTED, DONE }

/** Zahlen für die Filterknöpfe und die Hörstatistik. */
data class ArchiveCounts(
    val all: Int,
    val new: Int,
    val started: Int,
    val done: Int,
    /** Summe der Längen aller gehörten Folgen in Sekunden. */
    val heardSeconds: Double,
) {
    fun of(filter: ArchiveFilter): Int = when (filter) {
        ArchiveFilter.ALL -> all
        ArchiveFilter.NEW -> new
        ArchiveFilter.STARTED -> started
        ArchiveFilter.DONE -> done
    }
}

/** Ein Monat im Archiv. */
data class MonthGroup(
    /** `JJJJ-MM` */
    val key: String,
    val year: Int,
    /** 1..12, oder 0 wenn der Schlüssel kein Datum ist. */
    val month: Int,
    val episodes: List<Episode>,
    val unplayed: Int,
)

/**
 * Suche und Filter im Archiv. Die normalisierten Suchtexte je Folge werden einmal berechnet
 * und wiederverwendet; [searchIndex] ist der Inhalt von `suche.json` (oder `null`, solange er fehlt).
 */
class Archive(
    private val episodes: List<Episode>,
    private val searchIndex: Map<String, List<String>>? = null,
) {
    private val haystacks = HashMap<String, String>()

    /** Normalisierter Suchtext einer Folge: Datum, Themen, Kapitel und der Text aus `suche.json`. */
    fun haystack(episode: Episode): String = haystacks.getOrPut(episode.id) {
        TextSearch.normalize(
            listOf(
                episode.nice,
                episode.id,
                episode.topicsFull.joinToString(" "),
                episode.chapters.joinToString(" ") { it.title },
                searchIndex?.get(episode.id).orEmpty().joinToString(" "),
            ).joinToString(" "),
        )
    }

    /** Folgen, die zum Filter und zu allen Suchwörtern passen (Reihenfolge bleibt: neueste zuerst). */
    fun filter(filter: ArchiveFilter, query: String, progress: (String) -> Progress): List<Episode> {
        val tokens = TextSearch.tokens(query)
        return episodes.filter { e ->
            matchesFilter(filter, progress(e.id).state) &&
                (tokens.isEmpty() || TextSearch.matches(haystack(e), tokens))
        }
    }

    /** Ausschnitt aus dem Quellentext einer Folge rund um den ersten Treffer. */
    fun snippet(episode: Episode, tokens: List<String>): TextSearch.Snippet? {
        val source = searchIndex?.get(episode.id)?.firstOrNull().orEmpty()
        return TextSearch.snippet(source, tokens)
    }

    companion object {
        fun matchesFilter(filter: ArchiveFilter, state: PlayState): Boolean = when (filter) {
            ArchiveFilter.ALL -> true
            ArchiveFilter.NEW -> state == PlayState.NEW
            ArchiveFilter.STARTED -> state == PlayState.STARTED
            ArchiveFilter.DONE -> state == PlayState.DONE
        }

        fun counts(episodes: List<Episode>, progress: (String) -> Progress): ArchiveCounts {
            var new = 0
            var started = 0
            var done = 0
            var heard = 0.0
            for (e in episodes) {
                when (progress(e.id).state) {
                    PlayState.NEW -> new++
                    PlayState.STARTED -> started++
                    PlayState.DONE -> {
                        done++
                        heard += e.duration
                    }
                }
            }
            return ArchiveCounts(episodes.size, new, started, done, heard)
        }

        /** Gruppiert eine (absteigend sortierte) Liste nach Monaten. */
        fun groupByMonth(episodes: List<Episode>, progress: (String) -> Progress): List<MonthGroup> {
            val groups = LinkedHashMap<String, MutableList<Episode>>()
            for (e in episodes) groups.getOrPut(e.monthKey) { ArrayList() } += e
            return groups.map { (key, items) ->
                MonthGroup(
                    key = key,
                    year = key.take(4).toIntOrNull() ?: 0,
                    month = key.drop(5).toIntOrNull()?.takeIf { it in 1..12 } ?: 0,
                    episodes = items,
                    unplayed = items.count { progress(it.id).state == PlayState.NEW },
                )
            }
        }

        /** Erste angefangene Folge außer der geladenen, für „Weiterhören“. */
        fun resumeCandidate(episodes: List<Episode>, currentId: String?, progress: (String) -> Progress): Episode? =
            episodes.firstOrNull { it.id != currentId && progress(it.id).state == PlayState.STARTED }
    }
}
