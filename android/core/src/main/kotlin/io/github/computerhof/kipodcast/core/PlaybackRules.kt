package io.github.computerhof.kipodcast.core

import kotlin.math.abs
import kotlin.math.floor

/** Regeln der Wiedergabe, identisch zum Web-Player. Alle Zeiten in Sekunden. */
object PlaybackRules {
    val SPEEDS: List<Float> = listOf(0.8f, 1f, 1.15f, 1.25f, 1.5f, 1.75f, 2f)

    const val SKIP_SECONDS = 30
    const val SHORT_BACK_SECONDS = 10

    /** Ab dieser Position gilt eine Folge als „angefangen“. */
    const val STARTED_THRESHOLD_SECONDS = 30.0

    /** So viele Sekunden vor dem Ende gilt eine Folge als gehört. */
    const val DONE_TAIL_SECONDS = 20.0

    /** Schlaf-Timer in Minuten; [SLEEP_CHAPTER_END] steht für „bis Kapitelende“. */
    val SLEEP_MINUTES: List<Int> = listOf(10, 20, 30)
    const val SLEEP_CHAPTER_END = -1

    /** Index des Kapitels, in dem die Position liegt (0, wenn es keine Kapitel gibt). */
    fun chapterIndex(chapters: List<Chapter>, position: Double): Int {
        var index = 0
        chapters.forEachIndexed { k, c -> if (position >= c.start - 0.05) index = k }
        return index
    }

    /**
     * Ziel für „Kapitel vor/zurück“. Zurück springt zuerst an den Anfang des laufenden Kapitels,
     * wenn man schon mehr als drei Sekunden darin ist.
     */
    fun chapterJumpTarget(chapters: List<Chapter>, position: Double, delta: Int): Double {
        if (chapters.isEmpty()) return 0.0
        var step = delta
        val current = chapterIndex(chapters, position)
        if (step < 0 && position - chapters[current].start > 3) step = 0
        val target = (current + step).coerceIn(0, chapters.lastIndex)
        return chapters[target].start
    }

    /** Gibt es nach der Position noch ein weiteres Kapitel? */
    fun hasNextChapter(chapters: List<Chapter>, position: Double): Boolean =
        chapters.isNotEmpty() && chapterIndex(chapters, position) < chapters.lastIndex

    /** Position, an der eine Folge fortgesetzt wird (0 = von vorn). */
    fun resumePosition(progress: Progress, duration: Double): Double {
        val p = progress.position
        return if (!progress.done && p > 5 && (duration <= 0 || p < duration - 10)) p else 0.0
    }

    /** Kurz vor dem Ende gilt die Folge als gehört. */
    fun isFinished(position: Double, duration: Double): Boolean =
        duration > 0 && position > duration - DONE_TAIL_SECONDS

    /** Nächste nicht gehörte Folge für „Danach: nächste ungehörte“ (neueste zuerst). */
    fun nextUnplayed(episodes: List<Episode>, currentId: String?, progress: (String) -> Progress): Episode? =
        episodes.firstOrNull { it.id != currentId && !progress(it.id).done }

    /** Schlaf-Timer „Kapitelende“: Ist das Ende des laufenden Kapitels erreicht? */
    fun reachedChapterEnd(chapters: List<Chapter>, armedInChapter: Int, position: Double): Boolean {
        val next = chapters.getOrNull(armedInChapter + 1) ?: return false
        return position >= next.start - 0.4
    }

    /** Fortschritt einer Folge als Anteil 0..1 für die Balken im Archiv. */
    fun fraction(progress: Progress, duration: Double): Float = when {
        progress.done -> 1f
        duration <= 0 -> 0f
        else -> (progress.position / duration).coerceIn(0.0, 1.0).toFloat()
    }

    /** Zeit als `m:ss` oder `h:mm:ss`. */
    fun formatTime(seconds: Double): String {
        val s = maxOf(0L, floor(if (seconds.isNaN()) 0.0 else seconds).toLong())
        val h = s / 3600
        val m = (s / 60) % 60
        val x = (s % 60).toString().padStart(2, '0')
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$x" else "$m:$x"
    }

    /** Tempo als Beschriftung, z. B. „1,25×“. */
    fun formatSpeed(speed: Float): String {
        val text = if (abs(speed - speed.toInt()) < 0.001f) speed.toInt().toString() else speed.toString()
        return text.replace('.', ',') + "×"
    }

    /** Nächstliegendes erlaubtes Tempo. */
    fun nearestSpeed(speed: Float): Float = SPEEDS.minBy { abs(it - speed) }
}
