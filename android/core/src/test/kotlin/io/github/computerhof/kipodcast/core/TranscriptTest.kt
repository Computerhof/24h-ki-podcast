package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptTest {
    private val details = EpisodeDetails(
        id = "x",
        notesHtml = "",
        script = listOf(
            ScriptChapter(
                "Intro",
                listOf(
                    listOf(Sentence(0.1, "Guten Morgen."), Sentence(5.5, "Heute ist Donnerstag.")),
                    listOf(Sentence(11.0, "Der Überblick.")),
                ),
            ),
            ScriptChapter("Modelle", listOf(listOf(Sentence(20.0, "Gemini Titanium."), Sentence(null, "Ohne Zeit.")))),
        ),
    )
    private val document = Transcript.build(details)

    @Test
    fun `baut Zeilen und Satzbereiche`() {
        assertEquals(5, document.rows.size)
        assertEquals(Transcript.Row.Heading("Intro"), document.rows[0])
        val first = document.rows[1] as Transcript.Row.Paragraph
        assertEquals("Guten Morgen. Heute ist Donnerstag.", first.text)
        assertEquals(listOf(0, 1), first.parts.map { it.cue })
        assertEquals("Heute ist Donnerstag.", first.text.substring(first.parts[1].range))
        val last = document.rows[4] as Transcript.Row.Paragraph
        assertEquals(listOf(3, -1), last.parts.map { it.cue })
        assertEquals(listOf(0.1, 5.5, 11.0, 20.0), document.cues)
        assertTrue(document.isSynced)
    }

    @Test
    fun `findet den Satz zur Zeit`() {
        val cues = document.cues

        assertEquals(-1, Transcript.cueIndexAt(cues, 0.0))
        assertEquals(0, Transcript.cueIndexAt(cues, 0.1))
        assertEquals(0, Transcript.cueIndexAt(cues, 5.4))
        // Kleine Toleranz, damit ein Sprung auf den Satzanfang ihn sicher trifft.
        assertEquals(1, Transcript.cueIndexAt(cues, 5.46))
        assertEquals(2, Transcript.cueIndexAt(cues, 19.0))
        assertEquals(3, Transcript.cueIndexAt(cues, 9999.0))
        assertEquals(-1, Transcript.cueIndexAt(emptyList(), 10.0))
    }

    @Test
    fun `findet die Zeile eines Satzes`() {
        assertEquals(1, document.rowOfCue(0))
        assertEquals(1, document.rowOfCue(1))
        assertEquals(2, document.rowOfCue(2))
        assertEquals(4, document.rowOfCue(3))
        assertEquals(-1, document.rowOfCue(-1))
        assertEquals(-1, document.rowOfCue(99))
    }

    @Test
    fun `sucht im Skript akzent- und umlauttolerant`() {
        val matches = Transcript.search(document, "uberblick")

        assertEquals(1, matches.size)
        assertEquals(2, matches[0].row)
        assertEquals(listOf(4..12), matches[0].ranges)
        assertTrue(Transcript.search(document, "x").isEmpty())
        assertTrue(Transcript.search(document, "gibt es nicht").isEmpty())
        assertEquals(listOf(4), Transcript.search(document, "TITAN").map { it.row })
        assertEquals(listOf(1), Transcript.search(document, "  heute ist ").map { it.row })
    }

    @Test
    fun `echte Folge hat durchgehend Satz-Zeiten`() {
        val real = Transcript.build(PodcastJson.parseDetails(Fixtures.text("folge-2026-12-17.json")))

        assertTrue(real.isSynced)
        assertEquals(7, real.rows.count { it is Transcript.Row.Heading })
        val cue = Transcript.cueIndexAt(real.cues, 100.0)
        assertTrue(cue > 0)
        assertTrue(real.rowOfCue(cue) > 0)
    }
}
