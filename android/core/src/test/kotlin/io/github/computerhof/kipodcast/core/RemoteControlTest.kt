package io.github.computerhof.kipodcast.core

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSkipTest {
    // Kapitel: 0 · 100 · 300 · 1100, Länge 1200 Sekunden.
    private val chapters = Fixtures.defaultChapters
    private val duration = 1200.0
    private var now = 10_000L
    private val remote = RemoteSkip(AutoSkipGesture(nowMs = { now }))

    private fun press(direction: SkipDirection, from: String?, position: Double, list: List<Chapter> = chapters) =
        remote.target(direction, from, "a", list, position, duration)

    /** Absender, wie sie außerhalb des Autos vorkommen: System-UI, die App selbst, Bluetooth, Hersteller, unbekannt. */
    private val others = listOf(
        "com.android.systemui",
        "io.github.computerhof.kipodcast",
        "com.android.bluetooth",
        "android",
        "com.samsung.android.app.aodservice",
        "com.google.android.wearable.app",
        "",
        null,
    )

    @Test
    fun `Weiter springt fuer jeden Absender ausser Android Auto ins naechste Kapitel`() {
        for (sender in others) {
            assertEquals("Absender $sender", SkipTarget.Position(100.0), press(SkipDirection.FORWARD, sender, 20.0))
            assertEquals("Absender $sender", SkipTarget.Position(300.0), press(SkipDirection.FORWARD, sender, 100.0))
        }
    }

    @Test
    fun `Zurueck folgt fuer jeden Absender ausser Android Auto der Drei-Sekunden-Regel`() {
        for (sender in others) {
            // Mehr als drei Sekunden im Kapitel: an dessen Anfang.
            assertEquals("Absender $sender", SkipTarget.Position(100.0), press(SkipDirection.BACK, sender, 150.0))
            // In den ersten drei Sekunden: ins vorige Kapitel.
            assertEquals("Absender $sender", SkipTarget.Position(100.0), press(SkipDirection.BACK, sender, 302.0))
            assertEquals("Absender $sender", SkipTarget.Position(0.0), press(SkipDirection.BACK, sender, 100.0))
        }
    }

    @Test
    fun `zwei schnelle Druecke ausserhalb des Autos sind zwei Kapitel, kein Doppeldruck`() {
        assertEquals(SkipTarget.Position(100.0), press(SkipDirection.FORWARD, "com.android.systemui", 20.0))
        now += 200
        assertEquals(SkipTarget.Position(300.0), press(SkipDirection.FORWARD, "com.android.systemui", 100.0))
    }

    @Test
    fun `Weiter im letzten Kapitel beendet die Folge`() {
        for (sender in others) {
            assertEquals("Absender $sender", SkipTarget.EpisodeEnd, press(SkipDirection.FORWARD, sender, 1150.0))
        }
    }

    @Test
    fun `ohne Kapitel springen beide Tasten 30 Sekunden`() {
        val none = emptyList<Chapter>()
        assertEquals(SkipTarget.Position(180.0), press(SkipDirection.FORWARD, "com.android.systemui", 150.0, none))
        assertEquals(SkipTarget.Position(120.0), press(SkipDirection.BACK, "com.android.systemui", 150.0, none))
    }

    @Test
    fun `Android Auto bleibt bei Einzeldruck 30 Sekunden und Doppeldruck Kapitel`() {
        val auto = RemoteSkip.ANDROID_AUTO_PACKAGE
        assertEquals(SkipTarget.Position(180.0), press(SkipDirection.FORWARD, auto, 150.0))
        now += 200
        // Zweiter Druck im Zeitfenster: nächstes Kapitel, gerechnet von der Stelle vor dem ersten Druck.
        assertEquals(SkipTarget.Position(300.0), press(SkipDirection.FORWARD, auto, 180.0))
        now += 5_000
        assertEquals(SkipTarget.Position(270.0), press(SkipDirection.BACK, auto, 300.0))
    }

    @Test
    fun `ein Druck aus dem Auto macht den naechsten Druck der Medienkarte nicht zum Doppeldruck`() {
        assertEquals(SkipTarget.Position(50.0), press(SkipDirection.FORWARD, RemoteSkip.ANDROID_AUTO_PACKAGE, 20.0))
        now += 200
        assertEquals(SkipTarget.Position(100.0), press(SkipDirection.FORWARD, "com.android.systemui", 50.0))
    }

    @Test
    fun `nur das Paket von Android Auto gilt als Auto`() {
        assertTrue(RemoteSkip.isAndroidAuto("com.google.android.projection.gearhead"))
        for (sender in others) assertFalse("Absender $sender", RemoteSkip.isAndroidAuto(sender))
        assertFalse(RemoteSkip.isAndroidAuto("com.google.android.projection.gearhead.phone"))
    }
}

class RemoteCommandJournalTest {
    private val utc = ZoneId.of("UTC")

    // 18.12.2026, 07:45:40 UTC.
    private val at = 1_797_579_940_000L

    private fun command(kind: RemoteCommand.Kind, target: SkipTarget?, key: String? = null, at: Long = this.at) =
        RemoteCommand(at, kind, "com.android.systemui", key, from = 12.8, target = target)

    @Test
    fun `Zeile nennt Uhrzeit, Befehl, Absender und Sprung`() {
        assertEquals(
            "07:45:40 NEXT com.android.systemui 0:12 -> 0:49",
            command(RemoteCommand.Kind.NEXT, SkipTarget.Position(49.3)).line(utc),
        )
        assertEquals(
            "07:45:40 PREVIOUS (Auto) com.android.systemui 0:12 -> 0:00",
            command(RemoteCommand.Kind.PREVIOUS_AUTO, SkipTarget.Position(0.0)).line(utc),
        )
    }

    @Test
    fun `Zeile nennt die Medientaste, das Ende der Folge und Spruenge um 30 Sekunden`() {
        assertEquals(
            "07:45:40 NEXT com.android.systemui [MEDIA_NEXT com.android.bluetooth] 0:12 -> END",
            command(RemoteCommand.Kind.NEXT, SkipTarget.EpisodeEnd, key = "MEDIA_NEXT com.android.bluetooth").line(utc),
        )
        assertEquals(
            "07:45:40 +30 com.android.systemui 0:12 -> 30 s",
            command(RemoteCommand.Kind.FORWARD_30, target = null).line(utc),
        )
        assertEquals(
            "07:45:40 NEXT (Auto) com.android.systemui 0:12 -> -",
            command(RemoteCommand.Kind.NEXT_AUTO, SkipTarget.Stay).line(utc),
        )
    }

    @Test
    fun `Art des Befehls folgt Richtung und Absender`() {
        assertEquals(RemoteCommand.Kind.NEXT, RemoteCommand.skip(SkipDirection.FORWARD, auto = false))
        assertEquals(RemoteCommand.Kind.PREVIOUS, RemoteCommand.skip(SkipDirection.BACK, auto = false))
        assertEquals(RemoteCommand.Kind.NEXT_AUTO, RemoteCommand.skip(SkipDirection.FORWARD, auto = true))
        assertEquals(RemoteCommand.Kind.PREVIOUS_AUTO, RemoteCommand.skip(SkipDirection.BACK, auto = true))
        assertEquals(RemoteCommand.Kind.FORWARD_30, RemoteCommand.step(SkipDirection.FORWARD))
        assertEquals(RemoteCommand.Kind.BACK_30, RemoteCommand.step(SkipDirection.BACK))
    }

    @Test
    fun `Journal zeigt den neuesten Befehl zuerst und vergisst die aeltesten`() {
        val journal = RemoteCommandJournal(capacity = 3)
        var shown = emptyList<RemoteCommand>()
        for (i in 1..5) shown = journal.add(command(RemoteCommand.Kind.NEXT, SkipTarget.Position(i.toDouble()), at = at + i))
        assertEquals(listOf(at + 5, at + 4, at + 3), shown.map { it.atMillis })
    }

    @Test
    fun `der zurueckgegebene Stand aendert sich nicht mehr`() {
        val journal = RemoteCommandJournal()
        val first = journal.add(command(RemoteCommand.Kind.NEXT, SkipTarget.Position(1.0)))
        journal.add(command(RemoteCommand.Kind.NEXT, SkipTarget.Position(2.0)))
        assertEquals(1, first.size)
    }
}
