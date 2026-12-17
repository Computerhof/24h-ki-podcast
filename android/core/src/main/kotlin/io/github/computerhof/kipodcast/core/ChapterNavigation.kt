package io.github.computerhof.kipodcast.core

/** Richtung eines Sprungs: „Zurück“ oder „Weiter“. */
enum class SkipDirection { BACK, FORWARD }

/** Wohin ein Druck auf „Zurück“ oder „Weiter“ führt. */
sealed interface SkipTarget {
    /** Eine Stelle in der laufenden Folge, in Sekunden. */
    data class Position(val seconds: Double) : SkipTarget

    /** Hinter das letzte Kapitel bzw. über das Ende hinaus: Die Folge ist zu Ende. */
    data object EpisodeEnd : SkipTarget

    /** Nichts tun (der Druck ist schon erledigt). */
    data object Stay : SkipTarget
}

/**
 * „Weiter“ und „Zurück“ wie im Hörbuch. Gilt für die Tasten der App, die Benachrichtigung, den
 * Sperrbildschirm und Bluetooth-Kopfhörer. Alle Zeiten in Sekunden; [duration] 0 heißt „unbekannt“.
 */
object ChapterNavigation {
    /** So lange nach einem Kapitelanfang führt „Zurück“ noch ins vorige Kapitel. */
    const val RESTART_AFTER_SECONDS = 3.0

    /** Erst ab zwei Kapiteln gibt es etwas zu überspringen; sonst gilt ±30 Sekunden. */
    fun hasChapters(chapters: List<Chapter>): Boolean = chapters.size >= 2

    /**
     * Kapitelsprung ab [position].
     *
     * - Weiter: Anfang des nächsten Kapitels; im letzten Kapitel ist die Folge zu Ende.
     * - Zurück: mehr als drei Sekunden im Kapitel → Kapitelanfang; sonst das vorige Kapitel
     *   (im ersten Kapitel: Anfang der Folge).
     * - Ohne Kapitel: ±30 Sekunden.
     */
    fun chapter(direction: SkipDirection, chapters: List<Chapter>, position: Double, duration: Double): SkipTarget {
        if (!hasChapters(chapters)) return seconds(direction, position, duration)
        val current = PlaybackRules.chapterIndex(chapters, position)
        return when (direction) {
            SkipDirection.FORWARD ->
                if (current < chapters.lastIndex) SkipTarget.Position(chapters[current + 1].start) else SkipTarget.EpisodeEnd
            SkipDirection.BACK -> when {
                position - chapters[current].start > RESTART_AFTER_SECONDS -> SkipTarget.Position(chapters[current].start)
                current == 0 -> SkipTarget.Position(0.0)
                else -> SkipTarget.Position(chapters[current - 1].start)
            }
        }
    }

    /** Sprung um ±30 Sekunden ab [position]; über das Ende hinaus ist die Folge zu Ende. */
    fun seconds(direction: SkipDirection, position: Double, duration: Double): SkipTarget = when (direction) {
        SkipDirection.FORWARD -> {
            val target = position + PlaybackRules.SKIP_SECONDS
            if (duration > 0 && target >= duration) SkipTarget.EpisodeEnd else SkipTarget.Position(target)
        }
        SkipDirection.BACK -> SkipTarget.Position((position - PlaybackRules.SKIP_SECONDS).coerceAtLeast(0.0))
    }
}

/**
 * Android Auto (Bildschirmtasten und Lenkrad): Ein einzelner Druck springt sofort ±30 Sekunden. Kommt
 * innerhalb von [doublePressMs] ein zweiter Druck derselben Taste, wird daraus ein Kapitelsprung –
 * gerechnet von der Stelle **vor** dem ersten Druck, damit die 30 Sekunden nicht doppelt zählen und
 * ein Druck kurz vor einer Kapitelgrenze nicht ein Kapitel zu weit führt.
 *
 * Die Klasse rechnet nur; sie wartet nicht und kennt keine Uhr außer [nowMs] (für Tests austauschbar).
 */
class AutoSkipGesture(
    private val nowMs: () -> Long,
    private val doublePressMs: Long = DOUBLE_PRESS_MS,
) {
    private class Press(
        val direction: SkipDirection,
        val atMs: Long,
        val episodeId: String?,
        /** Stelle vor dem Druck. */
        val origin: Double,
        /** Der Druck hat die Folge schon beendet. */
        val ended: Boolean,
    )

    /** Der letzte Einzeldruck, solange ein zweiter ihn noch zum Doppeldruck machen kann. */
    private var first: Press? = null

    /**
     * Ein Druck auf „Weiter“ oder „Zurück“. [position] ist die Stelle im Augenblick des Drucks,
     * [episodeId] die laufende Folge. Das Ergebnis wird sofort ausgeführt.
     */
    fun press(
        direction: SkipDirection,
        episodeId: String?,
        chapters: List<Chapter>,
        position: Double,
        duration: Double,
    ): SkipTarget {
        val now = nowMs()
        val previous = first
        first = null

        // Ohne Kapitel hat ein Doppeldruck keine eigene Bedeutung: Jeder Druck zählt 30 Sekunden.
        if (!ChapterNavigation.hasChapters(chapters)) return ChapterNavigation.seconds(direction, position, duration)

        if (previous != null && previous.direction == direction && now - previous.atMs in 0..doublePressMs) {
            // Hat schon der erste Druck die Folge beendet, bleibt für den zweiten nichts zu tun –
            // auch dann nicht, wenn inzwischen die nächste Folge läuft.
            if (previous.ended) return SkipTarget.Stay
            if (previous.episodeId == episodeId) {
                return ChapterNavigation.chapter(direction, chapters, previous.origin, duration)
            }
        }

        val target = ChapterNavigation.seconds(direction, position, duration)
        first = Press(direction, now, episodeId, position, ended = target == SkipTarget.EpisodeEnd)
        return target
    }

    /** Vergisst einen offenen ersten Druck (z. B. wenn die Folge von außen gewechselt wird). */
    fun reset() {
        first = null
    }

    companion object {
        /** Zeitfenster für den zweiten Druck. */
        const val DOUBLE_PRESS_MS = 450L
    }
}
