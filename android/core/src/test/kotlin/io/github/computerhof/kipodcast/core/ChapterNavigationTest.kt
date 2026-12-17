package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterNavigationTest {
    // Kapitel: 0 · 100 · 300 · 1100, Länge 1200 Sekunden.
    private val chapters = Fixtures.defaultChapters
    private val duration = 1200.0

    private fun next(position: Double, list: List<Chapter> = chapters) =
        ChapterNavigation.chapter(SkipDirection.FORWARD, list, position, duration)

    private fun previous(position: Double, list: List<Chapter> = chapters) =
        ChapterNavigation.chapter(SkipDirection.BACK, list, position, duration)

    @Test
    fun `Weiter springt zum Anfang des naechsten Kapitels`() {
        assertEquals(SkipTarget.Position(100.0), next(20.0))
        assertEquals(SkipTarget.Position(300.0), next(100.0))
        assertEquals(SkipTarget.Position(1100.0), next(1099.0))
    }

    @Test
    fun `Weiter im letzten Kapitel beendet die Folge`() {
        assertEquals(SkipTarget.EpisodeEnd, next(1100.0))
        assertEquals(SkipTarget.EpisodeEnd, next(1199.0))
    }

    @Test
    fun `Zurueck springt nach mehr als drei Sekunden an den Kapitelanfang`() {
        assertEquals(SkipTarget.Position(100.0), previous(150.0))
        assertEquals(SkipTarget.Position(100.0), previous(103.1))
        assertEquals(SkipTarget.Position(0.0), previous(20.0))
    }

    @Test
    fun `Zurueck kurz nach dem Kapitelanfang springt ins vorige Kapitel`() {
        assertEquals(SkipTarget.Position(0.0), previous(102.0))
        assertEquals(SkipTarget.Position(100.0), previous(303.0))
        assertEquals(SkipTarget.Position(300.0), previous(1100.0))
    }

    @Test
    fun `Zurueck im ersten Kapitel fuehrt an den Anfang der Folge`() {
        assertEquals(SkipTarget.Position(0.0), previous(1.0))
        // Beginnt das erste Kapitel nicht bei null, ist das Ziel trotzdem der Anfang der Folge.
        val late = listOf(Chapter("Eins", 5.0), Chapter("Zwei", 100.0))
        assertEquals(SkipTarget.Position(0.0), previous(6.0, late))
        assertEquals(SkipTarget.Position(0.0), previous(2.0, late))
        assertEquals(SkipTarget.Position(5.0), previous(20.0, late))
    }

    @Test
    fun `ohne Kapitel gilt plus minus 30 Sekunden`() {
        assertFalse(ChapterNavigation.hasChapters(emptyList()))
        assertFalse(ChapterNavigation.hasChapters(listOf(Chapter("Alles", 0.0))))
        assertTrue(ChapterNavigation.hasChapters(chapters))

        assertEquals(SkipTarget.Position(80.0), next(50.0, emptyList()))
        assertEquals(SkipTarget.Position(20.0), previous(50.0, emptyList()))
        assertEquals(SkipTarget.Position(0.0), previous(12.0, emptyList()))
        // Ein einziges Kapitel ist keine Gliederung.
        assertEquals(SkipTarget.Position(80.0), next(50.0, listOf(Chapter("Alles", 0.0))))
    }

    @Test
    fun `30 Sekunden vor ueber das Ende hinaus beendet die Folge`() {
        assertEquals(SkipTarget.Position(1199.0), ChapterNavigation.seconds(SkipDirection.FORWARD, 1169.0, duration))
        assertEquals(SkipTarget.EpisodeEnd, ChapterNavigation.seconds(SkipDirection.FORWARD, 1170.0, duration))
        assertEquals(SkipTarget.EpisodeEnd, ChapterNavigation.seconds(SkipDirection.FORWARD, 1190.0, duration))
        // Länge unbekannt: einfach weiterspringen.
        assertEquals(SkipTarget.Position(1220.0), ChapterNavigation.seconds(SkipDirection.FORWARD, 1190.0, 0.0))
    }
}

class AutoSkipGestureTest {
    private val chapters = Fixtures.defaultChapters
    private val duration = 1200.0
    private var now = 10_000L
    private val gesture = AutoSkipGesture(nowMs = { now })

    private fun forward(position: Double, id: String? = "a", list: List<Chapter> = chapters) =
        gesture.press(SkipDirection.FORWARD, id, list, position, duration)

    private fun back(position: Double, id: String? = "a", list: List<Chapter> = chapters) =
        gesture.press(SkipDirection.BACK, id, list, position, duration)

    @Test
    fun `Einzeldruck springt sofort 30 Sekunden`() {
        assertEquals(SkipTarget.Position(180.0), forward(150.0))
        now += 5_000
        assertEquals(SkipTarget.Position(150.0), back(180.0))
        now += 5_000
        assertEquals(SkipTarget.Position(0.0), back(12.0))
    }

    @Test
    fun `Doppeldruck vor springt ins naechste Kapitel ab der Ursprungsstelle`() {
        assertEquals(SkipTarget.Position(180.0), forward(150.0))
        now += 300
        // Die Stelle beim zweiten Druck (180 und ein bisschen) spielt keine Rolle.
        assertEquals(SkipTarget.Position(300.0), forward(180.3))
    }

    @Test
    fun `Doppeldruck zurueck springt an den Kapitelanfang oder ins vorige Kapitel`() {
        // Mehr als drei Sekunden im Kapitel: an dessen Anfang.
        assertEquals(SkipTarget.Position(320.0), back(350.0))
        now += 200
        assertEquals(SkipTarget.Position(300.0), back(320.2))

        // Gleich am Kapitelanfang: ins vorige Kapitel.
        now += 5_000
        assertEquals(SkipTarget.Position(272.0), back(302.0))
        now += 200
        assertEquals(SkipTarget.Position(100.0), back(272.2))
    }

    @Test
    fun `Doppeldruck am Kapitelrand fuehrt nicht ein Kapitel zu weit`() {
        // 20 Sekunden vor der Grenze: Der erste Druck landet schon im nächsten Kapitel …
        assertEquals(SkipTarget.Position(310.0), forward(280.0))
        now += 400
        // … der Doppeldruck meint trotzdem dessen Anfang, nicht das übernächste Kapitel.
        assertEquals(SkipTarget.Position(300.0), forward(310.4))

        // Zurück: Der erste Druck landet im vorigen Kapitel, gemeint ist der Anfang des eigenen.
        now += 5_000
        assertEquals(SkipTarget.Position(280.0), back(310.0))
        now += 400
        assertEquals(SkipTarget.Position(300.0), back(280.4))
    }

    @Test
    fun `zweiter Druck genau am Ende des Zeitfensters zaehlt noch, danach nicht mehr`() {
        forward(150.0)
        now += AutoSkipGesture.DOUBLE_PRESS_MS
        assertEquals(SkipTarget.Position(300.0), forward(180.0))

        now += 5_000
        forward(150.0)
        now += AutoSkipGesture.DOUBLE_PRESS_MS + 1
        // Zu spät: ein zweiter Einzeldruck ab der aktuellen Stelle.
        assertEquals(SkipTarget.Position(210.5), forward(180.5))
    }

    @Test
    fun `Richtungswechsel ist kein Doppeldruck`() {
        assertEquals(SkipTarget.Position(180.0), forward(150.0))
        now += 200
        assertEquals(SkipTarget.Position(150.5), back(180.5))
    }

    @Test
    fun `dritter Druck beginnt von vorn`() {
        forward(150.0)
        now += 200
        assertEquals(SkipTarget.Position(300.0), forward(180.5))
        now += 200
        // Kein dritter Sprung im selben Zug: wieder ein Einzeldruck, jetzt ab dem Kapitelanfang.
        assertEquals(SkipTarget.Position(330.5), forward(300.5))
        now += 200
        assertEquals(SkipTarget.Position(1100.0), forward(330.75))
    }

    @Test
    fun `Doppeldruck im letzten Kapitel beendet die Folge`() {
        assertEquals(SkipTarget.Position(1140.0), forward(1110.0))
        now += 300
        assertEquals(SkipTarget.EpisodeEnd, forward(1140.3))
    }

    @Test
    fun `beendet schon der erste Druck die Folge, tut der zweite nichts mehr`() {
        assertEquals(SkipTarget.EpisodeEnd, forward(1185.0))
        now += 300
        // Inzwischen kann die nächste Folge laufen; sie darf nicht auch noch springen.
        assertEquals(SkipTarget.Stay, forward(40.0, id = "b"))
        now += 300
        // Der nächste Druck ist wieder ein gewöhnlicher Einzeldruck.
        assertEquals(SkipTarget.Position(70.5), forward(40.5, id = "b"))
    }

    @Test
    fun `Doppeldruck zurueck im ersten Kapitel fuehrt an den Anfang der Folge`() {
        assertEquals(SkipTarget.Position(0.0), back(2.0))
        now += 300
        assertEquals(SkipTarget.Position(0.0), back(0.3))
    }

    @Test
    fun `ohne Kapitel zaehlt jeder Druck 30 Sekunden`() {
        assertEquals(SkipTarget.Position(180.0), forward(150.0, list = emptyList()))
        now += 200
        assertEquals(SkipTarget.Position(210.5), forward(180.5, list = emptyList()))
        now += 200
        assertEquals(SkipTarget.Position(180.5), back(210.5, list = emptyList()))
    }

    @Test
    fun `wechselt die Folge zwischen zwei Druecken, ist der zweite ein Einzeldruck`() {
        forward(150.0, id = "a")
        now += 200
        assertEquals(SkipTarget.Position(50.0), forward(20.0, id = "b"))
    }

    @Test
    fun `nach reset ist ein offener erster Druck vergessen`() {
        forward(150.0)
        gesture.reset()
        now += 200
        assertEquals(SkipTarget.Position(210.5), forward(180.5))
    }
}
