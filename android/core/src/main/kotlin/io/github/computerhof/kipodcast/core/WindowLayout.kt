package io.github.computerhof.kipodcast.core

/**
 * Waagerechter Knick eines halb aufgeklappten Geräts (Flex-Modus): Ober- und Unterkante in dp,
 * gemessen ab der Oberkante des Fensters.
 */
data class Fold(val top: Float, val bottom: Float)

/** Wie der Player-Bereich das Fenster aufteilt. */
enum class PlayerLayout {
    /** Sehr kleines Fenster (Außendisplay eines Klapp-Telefons): nur Steuerung, alles Weitere über Reiter. */
    COMPACT,

    /** Flaches, breites Fenster (Telefon quer): Steuerung links, Inhalte rechts. */
    SIDE_BY_SIDE,

    /** Hohes Fenster: Steuerung oben, Inhalte darunter. */
    STACKED,

    /** Halb aufgeklappt: Inhalte über dem Knick, Steuerung darunter. */
    TABLETOP,
}

/** Regeln für die Aufteilung des Fensters. Alle Maße in dp und auf das ganze Fenster bezogen. */
object WindowLayout {
    /** Unter dieser Höhe passen Steuerung und Listen nicht mehr übereinander. */
    const val COMPACT_BELOW_HEIGHT = 480f

    /** Ab dieser Breite haben Steuerung und Inhalte auch in einem flachen Fenster nebeneinander Platz. */
    const val SIDE_BY_SIDE_FROM_WIDTH = 600f

    /** Schmaler passt die Reihe der fünf runden Tasten nicht. */
    const val COMPACT_BELOW_WIDTH = 320f

    private const val SIDE_BY_SIDE_BELOW_HEIGHT = 560f

    /** So viel Platz braucht jede Hälfte im Flex-Modus mindestens. */
    private const val TABLETOP_MIN_TOP = 220f
    private const val TABLETOP_MIN_BOTTOM = 260f

    /**
     * Aufteilung für ein Fenster der Größe [width] × [height]. [fold] ist nur gesetzt, wenn das
     * Gerät halb aufgeklappt ist und der Knick waagerecht durch das Fenster läuft.
     */
    fun playerLayout(width: Float, height: Float, fold: Fold? = null): PlayerLayout = when {
        fold != null && fold.top >= TABLETOP_MIN_TOP && height - fold.bottom >= TABLETOP_MIN_BOTTOM ->
            PlayerLayout.TABLETOP
        width < COMPACT_BELOW_WIDTH -> PlayerLayout.COMPACT
        height < COMPACT_BELOW_HEIGHT && width < SIDE_BY_SIDE_FROM_WIDTH -> PlayerLayout.COMPACT
        width > height && height < SIDE_BY_SIDE_BELOW_HEIGHT -> PlayerLayout.SIDE_BY_SIDE
        else -> PlayerLayout.STACKED
    }
}
