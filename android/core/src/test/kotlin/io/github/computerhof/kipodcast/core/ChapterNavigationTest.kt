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
