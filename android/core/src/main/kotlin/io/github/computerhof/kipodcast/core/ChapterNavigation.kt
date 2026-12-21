package io.github.computerhof.kipodcast.core

/** Richtung eines Sprungs: „Zurück“ oder „Weiter“. */
enum class SkipDirection { BACK, FORWARD }

/** Wohin ein Druck auf „Zurück“ oder „Weiter“ führt. */
sealed interface SkipTarget {
    /** Eine Stelle in der laufenden Folge, in Sekunden. */
    data class Position(val seconds: Double) : SkipTarget

    /** Hinter das letzte Kapitel bzw. über das Ende hinaus: Die Folge ist zu Ende. */
    data object EpisodeEnd : SkipTarget
}

/**
 * „Weiter“ und „Zurück“ wie im Hörbuch. Gilt für die Tasten der App, die Benachrichtigung, den
 * Sperrbildschirm und Bluetooth-Kopfhörer; Android Auto bekommt stattdessen immer [seconds]
 * ([RemoteSkip]). Alle Zeiten in Sekunden; [duration] 0 heißt „unbekannt“.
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
