package io.github.computerhof.kipodcast.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Ein Kapitel einer Folge; [start] in Sekunden. */
@Serializable
data class Chapter(
    val title: String = "",
    val start: Double = 0.0,
)

/**
 * Eine Folge, wie sie in `index.json` steht. Unbekannte Felder werden ignoriert,
 * weil das Format nur additiv erweitert wird.
 */
@Serializable
data class Episode(
    /** Datum im Format `JJJJ-MM-TT`; zugleich Sortierschlüssel. */
    val id: String,
    /** Langes Datum, z. B. „Donnerstag, 17.12.2026“. */
    val nice: String = "",
    /** Kurzes Datum, z. B. „Do 17.12.“. */
    val short: String = "",
    val topics: String = "",
    @SerialName("topics_full") val topicsFull: List<String> = emptyList(),
    /** Länge in Sekunden. */
    val duration: Double = 0.0,
    val file: String = "",
    val audio: String = "",
    val chapters: List<Chapter> = emptyList(),
    /** Veröffentlichungszeit nach RFC 2822. */
    val pub: String? = null,
    val details: String? = null,
    @SerialName("chapters_url") val chaptersUrl: String? = null,
) {
    /** Monatsschlüssel `JJJJ-MM` für die Gruppierung im Archiv. */
    val monthKey: String get() = id.take(7)
    val displayTitle: String get() = nice.ifBlank { id }
    val shortTitle: String get() = short.ifBlank { id }
    val durationMs: Long get() = (duration * 1000).toLong()
}

/** Ein Satz des Skripts; [start] ist `null`, wenn die Folge keine Satz-Zeiten hat. */
data class Sentence(val start: Double?, val text: String)

data class ScriptChapter(val title: String, val paragraphs: List<List<Sentence>>)

/** Inhalt von `folgen/<id>.json`: Shownotes und Skript. */
data class EpisodeDetails(
    val id: String,
    val notesHtml: String,
    val script: List<ScriptChapter>,
)

/** Hörstand einer Folge; [position] in Sekunden. */
data class Progress(val position: Double = 0.0, val done: Boolean = false) {
    val state: PlayState
        get() = when {
            done -> PlayState.DONE
            position > PlaybackRules.STARTED_THRESHOLD_SECONDS -> PlayState.STARTED
            else -> PlayState.NEW
        }

    companion object {
        val NONE = Progress()
    }
}

enum class PlayState { NEW, STARTED, DONE }

class PodcastFormatException(message: String, cause: Throwable? = null) : Exception(message, cause)
