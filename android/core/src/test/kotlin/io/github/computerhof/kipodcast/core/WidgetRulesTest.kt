package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetRulesTest {
    private val chapters = listOf(Chapter("Intro", 0.0), Chapter("Modelle", 100.0), Chapter("Forschung", 400.0))
    private val newest = Episode(id = "2026-12-17", duration = 1000.0, chapters = chapters)
    private val middle = Episode(id = "2026-12-16", duration = 1000.0, chapters = chapters)
    private val oldest = Episode(id = "2026-12-15", duration = 1000.0)
    private val episodes = listOf(newest, middle, oldest)

    private fun progress(vararg entries: Pair<String, Progress>): (String) -> Progress {
        val map = entries.toMap()
        return { id -> map[id] ?: Progress.NONE }
    }

    @Test
    fun `zeigt die Folge im Player`() {
        val shown = WidgetRules.episode(episodes, loadedId = middle.id, lastPlayedId = oldest.id, progress())
        assertEquals(middle, shown)
    }

    @Test
    fun `zeigt sonst die zuletzt gehörte, solange sie nicht zu Ende ist`() {
        val heard = progress(oldest.id to Progress(300.0))
        assertEquals(oldest, WidgetRules.episode(episodes, null, oldest.id, heard))
    }

    @Test
    fun `nach dem Ende der zuletzt gehörten folgt die nächste ungehörte`() {
        val heard = progress(newest.id to Progress(0.0, done = true), oldest.id to Progress(0.0, done = true))
        assertEquals(middle, WidgetRules.episode(episodes, null, oldest.id, heard))
    }

    @Test
    fun `ist alles gehört, bleibt die neueste Folge`() {
        val heard = progress(
            newest.id to Progress(0.0, done = true),
            middle.id to Progress(0.0, done = true),
            oldest.id to Progress(0.0, done = true),
        )
        assertEquals(newest, WidgetRules.episode(episodes, null, null, heard))
    }

    @Test
    fun `ohne Folgenliste gibt es nichts zu zeigen`() {
        val state = WidgetRules.state(emptyList(), null, -1, null, progress())
        assertNull(state.episode)
        assertEquals(-1, state.chapterIndex)
        assertEquals(0f, state.fraction, 0f)
    }

    @Test
    fun `Kapitel und Fortschritt ergeben sich aus der gemerkten Stelle`() {
        val state = WidgetRules.state(episodes, null, -1, newest.id, progress(newest.id to Progress(250.0)))
        assertEquals(newest, state.episode)
        assertEquals(1, state.chapterIndex)
        assertEquals(0.25f, state.fraction, 0.0001f)
    }

    @Test
    fun `für die Folge im Player gilt das Kapitel des Players`() {
        val state = WidgetRules.state(episodes, newest.id, 2, null, progress(newest.id to Progress(250.0)))
        assertEquals(2, state.chapterIndex)
    }

    @Test
    fun `ein unbekanntes Kapitel des Players wird aus der Stelle berechnet`() {
        val state = WidgetRules.state(episodes, newest.id, -1, null, progress(newest.id to Progress(450.0)))
        assertEquals(2, state.chapterIndex)
    }

    @Test
    fun `eine gehörte Folge ist ganz gefüllt, eine ohne Länge leer, eine ohne Kapitel hat keins`() {
        val done = WidgetRules.state(listOf(newest), newest.id, -1, null, progress(newest.id to Progress(0.0, done = true)))
        assertEquals(1f, done.fraction, 0f)
        val unknown = Episode(id = "2026-12-14", duration = 0.0)
        val state = WidgetRules.state(listOf(unknown), unknown.id, -1, null, progress(unknown.id to Progress(50.0)))
        assertEquals(0f, state.fraction, 0f)
        assertEquals(-1, state.chapterIndex)
    }
}
