package io.github.computerhof.kipodcast.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * „Weiter“/„Zurück“ von außerhalb der Oberfläche: Medienkarte in den Schnelleinstellungen,
 * Sperrbildschirm, Medienwidgets des Herstellers, Bluetooth-Kopfhörer, Uhr – und Android Auto.
 *
 * Die Belegung hängt allein am Absender: Für Android Auto springt jeder Druck 30 Sekunden
 * ([ChapterNavigation.seconds]) – nie kapitelweise, auch nicht bei zwei schnellen Drucken. Jeder
 * andere – auch ein unbekannter – springt kapitelweise ([ChapterNavigation.chapter]), so wie die
 * Tasten der App.
 *
 * Die Regel hat kein Gedächtnis: Jeder Druck zählt für sich, ab der Stelle im Augenblick des Drucks.
 */
object RemoteSkip {
    /** Paket der Android-Auto-App auf dem Telefon; über sie kommen auch die Lenkradtasten. */
    const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"

    fun isAndroidAuto(controllerPackage: String?): Boolean = controllerPackage == ANDROID_AUTO_PACKAGE

    /** Wohin der Druck führt. [controllerPackage] ist das Paket des Absenders, soweit bekannt. */
    fun target(
        direction: SkipDirection,
        controllerPackage: String?,
        chapters: List<Chapter>,
        position: Double,
        duration: Double,
    ): SkipTarget =
        if (isAndroidAuto(controllerPackage)) {
            ChapterNavigation.seconds(direction, position, duration)
        } else {
            ChapterNavigation.chapter(direction, chapters, position, duration)
        }
}

/**
 * Ein Befehl, der von außerhalb der Oberfläche beim Wiedergabedienst ankam – für Rückfragen, wenn die
 * Mediensteuerung eines Geräts sich anders verhält als erwartet.
 */
data class RemoteCommand(
    /** Zeitpunkt (Systemuhr, Millisekunden). */
    val atMillis: Long,
    val kind: Kind,
    /** Paket des Absenders, wie die Mediensitzung ihn nennt. */
    val origin: String,
    /** Medientaste und ihr Absender, falls der Befehl als Tastendruck kam (z. B. vom Kopfhörer). */
    val key: String?,
    /** Stelle vor dem Befehl in Sekunden. */
    val from: Double,
    /** Ergebnis eines Sprungs über „Weiter“/„Zurück“; `null` beim Vor-/Zurückspulen um 30 Sekunden. */
    val target: SkipTarget?,
) {
    enum class Kind(val label: String) {
        NEXT("NEXT"),
        PREVIOUS("PREVIOUS"),

        /** „Weiter“/„Zurück“ von Android Auto: immer 30 Sekunden, nie kapitelweise. */
        NEXT_AUTO("NEXT (Auto)"),
        PREVIOUS_AUTO("PREVIOUS (Auto)"),

        /** Vor-/Zurückspulen: die ±30-s-Tasten der Medienkarte oder die Spultasten eines Kopfhörers. */
        FORWARD_30("+30"),
        BACK_30("-30"),
    }

    /**
     * Eine Zeile für die Anzeige und das Protokoll, bewusst ohne Übersetzung:
     * `07:45:40 NEXT com.android.systemui 0:12 -> 0:49`.
     */
    fun line(zone: ZoneId = ZoneId.systemDefault()): String {
        val clock = CLOCK.format(Instant.ofEpochMilli(atMillis).atZone(zone))
        val result = when (target) {
            is SkipTarget.Position -> PlaybackRules.formatTime(target.seconds)
            SkipTarget.EpisodeEnd -> "END"
            null -> "30 s"
        }
        val sender = if (key != null) "$origin [$key]" else origin
        return "$clock ${kind.label} $sender ${PlaybackRules.formatTime(from)} -> $result"
    }

    companion object {
        private val CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")

        fun skip(direction: SkipDirection, auto: Boolean): Kind = when (direction) {
            SkipDirection.FORWARD -> if (auto) Kind.NEXT_AUTO else Kind.NEXT
            SkipDirection.BACK -> if (auto) Kind.PREVIOUS_AUTO else Kind.PREVIOUS
        }

        fun step(direction: SkipDirection): Kind = when (direction) {
            SkipDirection.FORWARD -> Kind.FORWARD_30
            SkipDirection.BACK -> Kind.BACK_30
        }
    }
}

/** Die letzten Befehle von außen, der neueste zuerst. Hält nur [capacity] Einträge und nur im Speicher. */
class RemoteCommandJournal(private val capacity: Int = CAPACITY) {
    private val entries = ArrayDeque<RemoteCommand>()

    /** Nimmt [command] auf und gibt den neuen Stand zurück. */
    fun add(command: RemoteCommand): List<RemoteCommand> {
        entries.addFirst(command)
        while (entries.size > capacity) entries.removeLast()
        return entries.toList()
    }

    companion object {
        const val CAPACITY = 8
    }
}
