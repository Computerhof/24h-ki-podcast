package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRulesTest {
    private val chapters = Fixtures.defaultChapters

    @Test
    fun `findet das laufende Kapitel`() {
        assertEquals(0, PlaybackRules.chapterIndex(chapters, 0.0))
        assertEquals(0, PlaybackRules.chapterIndex(chapters, 99.9))
        assertEquals(1, PlaybackRules.chapterIndex(chapters, 99.96))
        assertEquals(1, PlaybackRules.chapterIndex(chapters, 100.0))
        assertEquals(3, PlaybackRules.chapterIndex(chapters, 5000.0))
        assertEquals(0, PlaybackRules.chapterIndex(emptyList(), 50.0))
    }

    @Test
    fun `Kapitel vor springt zum naechsten und bleibt am Ende stehen`() {
        assertEquals(100.0, PlaybackRules.chapterJumpTarget(chapters, 20.0, +1), 0.0)
        assertEquals(1100.0, PlaybackRules.chapterJumpTarget(chapters, 1150.0, +1), 0.0)
        assertTrue(PlaybackRules.hasNextChapter(chapters, 20.0))
        assertFalse(PlaybackRules.hasNextChapter(chapters, 1150.0))
    }

    @Test
    fun `Kapitel zurueck springt erst an den Kapitelanfang`() {
        // Mehr als drei Sekunden im Kapitel: zurück an dessen Anfang.
        assertEquals(100.0, PlaybackRules.chapterJumpTarget(chapters, 150.0, -1), 0.0)
        // Gleich am Anfang: ins vorige Kapitel.
        assertEquals(0.0, PlaybackRules.chapterJumpTarget(chapters, 102.0, -1), 0.0)
        assertEquals(0.0, PlaybackRules.chapterJumpTarget(chapters, 1.0, -1), 0.0)
        assertEquals(0.0, PlaybackRules.chapterJumpTarget(emptyList(), 50.0, -1), 0.0)
    }

    @Test
    fun `setzt nur an sinnvollen Stellen fort`() {
        assertEquals(400.0, PlaybackRules.resumePosition(Progress(400.0), 1200.0), 0.0)
        assertEquals(0.0, PlaybackRules.resumePosition(Progress(4.0), 1200.0), 0.0)
        assertEquals(0.0, PlaybackRules.resumePosition(Progress(1195.0), 1200.0), 0.0)
        assertEquals(0.0, PlaybackRules.resumePosition(Progress(400.0, done = true), 1200.0), 0.0)
        // Länge unbekannt: trotzdem fortsetzen.
        assertEquals(400.0, PlaybackRules.resumePosition(Progress(400.0), 0.0), 0.0)
    }

    @Test
    fun `Folge gilt kurz vor dem Ende als gehoert`() {
        assertFalse(PlaybackRules.isFinished(1179.0, 1200.0))
        assertTrue(PlaybackRules.isFinished(1181.0, 1200.0))
        assertFalse(PlaybackRules.isFinished(10.0, 0.0))
    }

    @Test
    fun `Hoerstand - neu, angefangen, gehoert`() {
        assertEquals(PlayState.NEW, Progress().state)
        assertEquals(PlayState.NEW, Progress(30.0).state)
        assertEquals(PlayState.STARTED, Progress(30.5).state)
        assertEquals(PlayState.DONE, Progress(0.0, done = true).state)
        assertEquals(1f, PlaybackRules.fraction(Progress(0.0, done = true), 1200.0), 0f)
        assertEquals(0.25f, PlaybackRules.fraction(Progress(300.0), 1200.0), 0.0001f)
        assertEquals(0f, PlaybackRules.fraction(Progress(300.0), 0.0), 0f)
    }

    @Test
    fun `naechste ungehoerte Folge ueberspringt die laufende und gehoerte`() {
        val episodes = listOf("2026-03-03", "2026-03-02", "2026-03-01").map { Fixtures.episode(it) }
        val progress = mapOf("2026-03-02" to Progress(done = true))

        val next = PlaybackRules.nextUnplayed(episodes, "2026-03-03") { progress[it] ?: Progress.NONE }

        assertEquals("2026-03-01", next?.id)
        assertNull(PlaybackRules.nextUnplayed(episodes.take(1), "2026-03-03") { Progress.NONE })
    }

    @Test
    fun `Schlaf-Timer Kapitelende greift kurz vor dem naechsten Kapitel`() {
        assertFalse(PlaybackRules.reachedChapterEnd(chapters, 1, 299.0))
        assertTrue(PlaybackRules.reachedChapterEnd(chapters, 1, 299.7))
        // Im letzten Kapitel gibt es kein Kapitelende vor dem Folgenende.
        assertFalse(PlaybackRules.reachedChapterEnd(chapters, 3, 5000.0))
    }

    @Test
    fun `formatiert Zeiten und Tempo`() {
        assertEquals("0:00", PlaybackRules.formatTime(-3.0))
        assertEquals("0:07", PlaybackRules.formatTime(7.9))
        assertEquals("21:39", PlaybackRules.formatTime(1299.1))
        assertEquals("1:01:05", PlaybackRules.formatTime(3665.0))
        assertEquals("1×", PlaybackRules.formatSpeed(1f))
        assertEquals("1,25×", PlaybackRules.formatSpeed(1.25f))
        assertEquals("0,8×", PlaybackRules.formatSpeed(0.8f))
        assertEquals(1.25f, PlaybackRules.nearestSpeed(1.3f), 0f)
        assertEquals(2f, PlaybackRules.nearestSpeed(3f), 0f)
    }
}
