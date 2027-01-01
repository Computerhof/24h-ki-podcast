package io.github.computerhof.kipodcast.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * „Weiter“/„Zurück“ von außerhalb der Oberfläche: Medienkarte in den Schnelleinstellungen,
 * Sperrbildschirm, Medienwidgets des Herstellers, Bluetooth-Kopfhörer, Uhr – und Android Auto.
 *
 * Im Auto springt jeder Druck 30 Sekunden ([ChapterNavigation.seconds]) – nie kapitelweise, auch nicht
 * bei zwei schnellen Drucken. „Im Auto“ heißt: Der Absender ist Android Auto, oder das Telefon ist mit
 * Android Auto verbunden. Im zweiten Fall ist der Absender egal, denn manche Autos schicken die
 * Lenkradtasten über Bluetooth; die App sieht dann nur eine Medientaste des Systems. Sonst – auch bei
 * unbekanntem Absender oder unbekannter Verbindung – geht es kapitelweise ([ChapterNavigation.chapter]),
 * so wie mit den Tasten der App.
 *
 * Die Regel hat kein Gedächtnis: Jeder Druck zählt für sich, ab der Stelle im Augenblick des Drucks.
 */
object RemoteSkip {
    /** Was ein Druck auf „Weiter“/„Zurück“ bewirkt und warum. */
    enum class Rule {
        /** Kapitelweise: am Handy, am Kopfhörer und mit den Kapiteltasten der App. */
        CHAPTER,

        /** 30 Sekunden, weil der Druck von Android Auto kam. */
        AUTO_SENDER,

        /** 30 Sekunden, weil Android Auto verbunden ist; der Absender war ein anderer. */
        AUTO_CONNECTED,
    }

    /** Paket der Android-Auto-App auf dem Telefon; über sie kommen meist auch die Lenkradtasten. */
    const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"

    fun isAndroidAuto(controllerPackage: String?): Boolean = controllerPackage == ANDROID_AUTO_PACKAGE

    /**
     * Regel für einen Druck von außen. [controllerPackage] ist das Paket des Absenders, soweit bekannt;
     * [autoConnected] sagt, ob das Telefon mit Android Auto verbunden ist (unbekannt = `false`).
     */
    fun rule(controllerPackage: String?, autoConnected: Boolean): Rule = when {
        isAndroidAuto(controllerPackage) -> Rule.AUTO_SENDER
        autoConnected -> Rule.AUTO_CONNECTED
        else -> Rule.CHAPTER
    }

    /** Wohin der Druck nach [rule] führt. */
    fun target(
        direction: SkipDirection,
        rule: Rule,
        chapters: List<Chapter>,
        position: Double,
        duration: Double,
    ): SkipTarget = when (rule) {
        Rule.CHAPTER -> ChapterNavigation.chapter(direction, chapters, position, duration)
        Rule.AUTO_SENDER, Rule.AUTO_CONNECTED -> ChapterNavigation.seconds(direction, position, duration)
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

        /** „Weiter“/„Zurück“ von einem anderen Absender, während Android Auto verbunden ist: 30 Sekunden. */
        NEXT_AUTO_CONNECTED("NEXT (Auto connected)"),
        PREVIOUS_AUTO_CONNECTED("PREVIOUS (Auto connected)"),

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

        fun skip(direction: SkipDirection, rule: RemoteSkip.Rule): Kind {
            val forward = direction == SkipDirection.FORWARD
            return when (rule) {
                RemoteSkip.Rule.CHAPTER -> if (forward) Kind.NEXT else Kind.PREVIOUS
                RemoteSkip.Rule.AUTO_SENDER -> if (forward) Kind.NEXT_AUTO else Kind.PREVIOUS_AUTO
                RemoteSkip.Rule.AUTO_CONNECTED ->
                    if (forward) Kind.NEXT_AUTO_CONNECTED else Kind.PREVIOUS_AUTO_CONNECTED
            }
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
