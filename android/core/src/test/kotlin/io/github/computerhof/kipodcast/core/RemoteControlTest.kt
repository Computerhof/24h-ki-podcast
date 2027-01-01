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
    private val auto = RemoteSkip.ANDROID_AUTO_PACKAGE

    private fun press(direction: SkipDirection, from: String?, position: Double, list: List<Chapter> = chapters) =
        RemoteSkip.target(direction, RemoteSkip.rule(from, autoConnected = false), list, position, duration)

    private fun pressConnected(direction: SkipDirection, from: String?, position: Double) =
        RemoteSkip.target(direction, RemoteSkip.rule(from, autoConnected = true), chapters, position, duration)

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
    fun `zwei Druecke hintereinander ausserhalb des Autos sind zwei Kapitel`() {
        assertEquals(SkipTarget.Position(100.0), press(SkipDirection.FORWARD, "com.android.systemui", 20.0))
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
    fun `Android Auto springt mit Weiter immer 30 Sekunden vor, nie ins naechste Kapitel`() {
        // Mitten im Kapitel (100 bis 300): 30 Sekunden, nicht der Anfang des nächsten bei 300.
        assertEquals(SkipTarget.Position(180.0), press(SkipDirection.FORWARD, auto, 150.0))
        // Kurz vor einer Kapitelgrenze: 30 Sekunden darüber hinaus, nicht auf die Grenze.
        assertEquals(SkipTarget.Position(310.0), press(SkipDirection.FORWARD, auto, 280.0))
        // Genau auf einem Kapitelanfang: 30 Sekunden, nicht das übernächste Kapitel.
        assertEquals(SkipTarget.Position(130.0), press(SkipDirection.FORWARD, auto, 100.0))
        // Im letzten Kapitel (ab 1100) mit genug Rest: 30 Sekunden, die Folge läuft weiter.
        assertEquals(SkipTarget.Position(1140.0), press(SkipDirection.FORWARD, auto, 1110.0))
    }

    @Test
    fun `Android Auto springt mit Zurueck immer 30 Sekunden zurueck, nie an einen Kapitelanfang`() {
        // Mehr als drei Sekunden im Kapitel: 30 Sekunden, nicht dessen Anfang bei 100.
        assertEquals(SkipTarget.Position(120.0), press(SkipDirection.BACK, auto, 150.0))
        // In den ersten drei Sekunden eines Kapitels: 30 Sekunden, nicht der Anfang des vorigen bei 100.
        assertEquals(SkipTarget.Position(272.0), press(SkipDirection.BACK, auto, 302.0))
        assertEquals(SkipTarget.Position(270.0), press(SkipDirection.BACK, auto, 300.0))
        // Näher als 30 Sekunden am Anfang der Folge: an den Anfang.
        assertEquals(SkipTarget.Position(0.0), press(SkipDirection.BACK, auto, 12.0))
    }

    @Test
    fun `mehrere Druecke aus dem Auto hintereinander zaehlen je 30 Sekunden, kein Doppeldruck`() {
        // Drei Drucke vor, jeder ab der Stelle, an der der vorige gelandet ist: 150 → 180 → 210 → 240.
        var position = 150.0
        repeat(3) {
            val target = press(SkipDirection.FORWARD, auto, position)
            assertEquals(SkipTarget.Position(position + 30.0), target)
            position = (target as SkipTarget.Position).seconds
        }
        // Und drei zurück, über den Kapitelanfang bei 300 hinweg: 330 → 300 → 270 → 240.
        position = 330.0
        repeat(3) {
            val target = press(SkipDirection.BACK, auto, position)
            assertEquals(SkipTarget.Position(position - 30.0), target)
            position = (target as SkipTarget.Position).seconds
        }
    }

    @Test
    fun `30 Sekunden vor ueber das Ende hinaus beenden auch im Auto die Folge`() {
        assertEquals(SkipTarget.Position(1199.0), press(SkipDirection.FORWARD, auto, 1169.0))
        assertEquals(SkipTarget.EpisodeEnd, press(SkipDirection.FORWARD, auto, 1185.0))
    }

    @Test
    fun `ohne Kapitel springt auch das Auto 30 Sekunden`() {
        val none = emptyList<Chapter>()
        assertEquals(SkipTarget.Position(180.0), press(SkipDirection.FORWARD, auto, 150.0, none))
        assertEquals(SkipTarget.Position(120.0), press(SkipDirection.BACK, auto, 150.0, none))
    }

    @Test
    fun `ein Druck aus dem Auto aendert nichts an den Kapitel-Spruengen der anderen Absender`() {
        assertEquals(SkipTarget.Position(50.0), press(SkipDirection.FORWARD, auto, 20.0))
        for (sender in others) {
            assertEquals("Absender $sender", SkipTarget.Position(100.0), press(SkipDirection.FORWARD, sender, 50.0))
            assertEquals("Absender $sender", SkipTarget.Position(0.0), press(SkipDirection.BACK, sender, 50.0))
        }
        assertEquals(SkipTarget.Position(80.0), press(SkipDirection.FORWARD, auto, 50.0))
    }

    @Test
    fun `mit Android Auto verbunden springt Weiter von jedem Absender 30 Sekunden`() {
        for (sender in others + auto) {
            assertEquals("Absender $sender", SkipTarget.Position(180.0), pressConnected(SkipDirection.FORWARD, sender, 150.0))
            // Auch kurz vor einer Kapitelgrenze und im letzten Kapitel.
            assertEquals("Absender $sender", SkipTarget.Position(310.0), pressConnected(SkipDirection.FORWARD, sender, 280.0))
            assertEquals("Absender $sender", SkipTarget.Position(1140.0), pressConnected(SkipDirection.FORWARD, sender, 1110.0))
        }
    }

    @Test
    fun `mit Android Auto verbunden springt Zurueck von jedem Absender 30 Sekunden`() {
        for (sender in others + auto) {
            assertEquals("Absender $sender", SkipTarget.Position(120.0), pressConnected(SkipDirection.BACK, sender, 150.0))
            assertEquals("Absender $sender", SkipTarget.Position(272.0), pressConnected(SkipDirection.BACK, sender, 302.0))
            assertEquals("Absender $sender", SkipTarget.Position(0.0), pressConnected(SkipDirection.BACK, sender, 12.0))
        }
    }

    @Test
    fun `nach dem Trennen springen Bluetooth und System wieder kapitelweise`() {
        for (sender in others) {
            assertEquals("Absender $sender", SkipTarget.Position(180.0), pressConnected(SkipDirection.FORWARD, sender, 150.0))
            assertEquals("Absender $sender", SkipTarget.Position(300.0), press(SkipDirection.FORWARD, sender, 180.0))
            assertEquals("Absender $sender", SkipTarget.Position(100.0), press(SkipDirection.BACK, sender, 180.0))
        }
    }

    @Test
    fun `die Regel nennt den Grund`() {
        for (connected in listOf(true, false)) {
            assertEquals(RemoteSkip.Rule.AUTO_SENDER, RemoteSkip.rule(auto, connected))
        }
        for (sender in others) {
            assertEquals("Absender $sender", RemoteSkip.Rule.AUTO_CONNECTED, RemoteSkip.rule(sender, autoConnected = true))
            assertEquals("Absender $sender", RemoteSkip.Rule.CHAPTER, RemoteSkip.rule(sender, autoConnected = false))
        }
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
        assertEquals(
            "07:45:40 NEXT (Auto) com.android.systemui 0:12 -> 0:42",
            command(RemoteCommand.Kind.NEXT_AUTO, SkipTarget.Position(42.8)).line(utc),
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
    }

    @Test
    fun `Zeile laesst erkennen, dass die Auto-Verbindung den Ausschlag gab`() {
        assertEquals(
            "07:45:40 NEXT (Auto connected) com.android.systemui [MEDIA_NEXT com.android.bluetooth] 0:12 -> 0:42",
            command(
                RemoteCommand.Kind.NEXT_AUTO_CONNECTED,
                SkipTarget.Position(42.8),
                key = "MEDIA_NEXT com.android.bluetooth",
            ).line(utc),
        )
        assertEquals(
            "07:45:40 PREVIOUS (Auto connected) com.android.systemui 0:12 -> 0:00",
            command(RemoteCommand.Kind.PREVIOUS_AUTO_CONNECTED, SkipTarget.Position(0.0)).line(utc),
        )
    }

    @Test
    fun `Art des Befehls folgt Richtung und Regel`() {
        fun kinds(rule: RemoteSkip.Rule) =
            listOf(RemoteCommand.skip(SkipDirection.FORWARD, rule), RemoteCommand.skip(SkipDirection.BACK, rule))
        assertEquals(listOf(RemoteCommand.Kind.NEXT, RemoteCommand.Kind.PREVIOUS), kinds(RemoteSkip.Rule.CHAPTER))
        assertEquals(
            listOf(RemoteCommand.Kind.NEXT_AUTO, RemoteCommand.Kind.PREVIOUS_AUTO),
            kinds(RemoteSkip.Rule.AUTO_SENDER),
        )
        assertEquals(
            listOf(RemoteCommand.Kind.NEXT_AUTO_CONNECTED, RemoteCommand.Kind.PREVIOUS_AUTO_CONNECTED),
            kinds(RemoteSkip.Rule.AUTO_CONNECTED),
        )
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
