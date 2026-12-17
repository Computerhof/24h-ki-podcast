package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastJsonTest {
    @Test
    fun `liest die echte index_json`() {
        val episodes = PodcastJson.parseIndex(Fixtures.text("index.json"))

        assertEquals(listOf("2026-12-17", "2026-12-16"), episodes.map { it.id })
        val first = episodes.first()
        assertEquals("Donnerstag, 17.12.2026", first.nice)
        assertEquals("Do 17.12.", first.short)
        assertEquals(1299.1, first.duration, 0.001)
        assertEquals("https://computerhof.github.io/24h-ki-podcast/audio/folge-2026-12-17-mobil.mp3", first.audio)
        assertEquals(7, first.chapters.size)
        assertEquals("Intro & Überblick", first.chapters.first().title)
        assertEquals(96.7, first.chapters[1].start, 0.001)
        assertEquals(5, first.topicsFull.size)
        assertEquals("Thu, 17 Dec 2026 05:45:00 +0100", first.pub)
        assertEquals("2026-12", first.monthKey)
    }

    @Test
    fun `ignoriert unbekannte Felder und sortiert neueste zuerst`() {
        val json = """
            {"version":2,"neu":true,"episodes":[
              {"id":"2026-01-02","audio":"https://example.invalid/a2.mp3","zukunft":{"x":1}},
              {"id":"2026-03-01","audio":"https://example.invalid/a3.mp3","chapters":[{"title":"B","start":50,"extra":1},{"title":"A","start":0}]},
              {"id":"2026-01-02","audio":"https://example.invalid/doppelt.mp3"},
              {"id":"","audio":"https://example.invalid/leer.mp3"},
              {"id":"2026-02-01"}
            ]}
        """.trimIndent()

        val episodes = PodcastJson.parseIndex(json)

        assertEquals(listOf("2026-03-01", "2026-01-02"), episodes.map { it.id })
        assertEquals(listOf("A", "B"), episodes[0].chapters.map { it.title })
        // Ohne Kapitel entsteht genau eines ab Sekunde 0, damit die Kapitel-Logik immer etwas hat.
        assertEquals(listOf(Chapter("2026-01-02", 0.0)), episodes[1].chapters)
        assertEquals("https://example.invalid/a2.mp3", episodes[1].audio)
    }

    @Test
    fun `akzeptiert eine nackte Liste und null-Werte`() {
        val episodes = PodcastJson.parseIndex(
            """[{"id":"2026-05-05","audio":"https://example.invalid/x.mp3","nice":null,"pub":null,"topics_full":null}]""",
        )

        assertEquals(1, episodes.size)
        assertEquals("2026-05-05", episodes[0].displayTitle)
        assertNull(episodes[0].pub)
        assertTrue(episodes[0].topicsFull.isEmpty())
    }

    @Test
    fun `verwirft unsichere Kennungen und Audio ohne HTTPS`() {
        // Die Kennung wird Teil von Dateinamen; Pfadangaben dürfen nie durchkommen.
        val json = """
            [{"id":"../../etc/passwd","audio":"https://example.invalid/a.mp3"},
             {"id":"..","audio":"https://example.invalid/b.mp3"},
             {"id":"2026-01-01/x","audio":"https://example.invalid/c.mp3"},
             {"id":"2026-01-02","audio":"http://example.invalid/unverschluesselt.mp3"},
             {"id":"2026-01-03","audio":"file:///data/data/geheim"},
             {"id":"2026-01-04","audio":"https://example.invalid/gut.mp3"}]
        """.trimIndent()

        assertEquals(listOf("2026-01-04"), PodcastJson.parseIndex(json).map { it.id })
    }

    @Test
    fun `Zwischenspeicher-Format laesst sich wieder lesen`() {
        val episodes = PodcastJson.parseIndex(Fixtures.text("index.json"))

        assertEquals(episodes, PodcastJson.parseIndex(PodcastJson.encodeIndex(episodes)))
    }

    @Test
    fun `meldet kaputte Daten als Formatfehler`() {
        assertThrows(PodcastFormatException::class.java) { PodcastJson.parseIndex("<html>404</html>") }
        assertThrows(PodcastFormatException::class.java) { PodcastJson.parseIndex("""{"version":1}""") }
        assertThrows(PodcastFormatException::class.java) { PodcastJson.parseIndex("""{"episodes":[{"audio":"x"}]}""") }
        assertThrows(PodcastFormatException::class.java) { PodcastJson.parseDetails("[]") }
    }

    @Test
    fun `liest Shownotes und Skript einer echten Folge`() {
        val details = PodcastJson.parseDetails(Fixtures.text("folge-2026-12-17.json"))

        assertEquals("2026-12-17", details.id)
        assertTrue(details.notesHtml.contains("<h3>Quellen</h3>"))
        assertEquals(7, details.script.size)
        assertEquals("Intro & Überblick", details.script.first().title)
        val firstSentence = details.script.first().paragraphs.first().first()
        assertEquals(0.1, firstSentence.start!!, 0.001)
        assertEquals("Guten Morgen und willkommen zum 24-Stunden-KI-Podcast.", firstSentence.text)

        val starts = details.script.flatMap { c -> c.paragraphs.flatten() }.mapNotNull { it.start }
        assertTrue(starts.size > 100)
        assertEquals(starts.sorted(), starts)
    }

    @Test
    fun `Skript ohne Zeiten bleibt lesbar`() {
        val details = PodcastJson.parseDetails(
            """{"id":"x","notes_html":"<p>n</p>","kapitel":[{"title":"K","paras":[[[null,"Eins."],[null,"Zwei."]],[],["Drei."]]}]}""",
        )

        val paragraphs = details.script.single().paragraphs
        assertEquals(2, paragraphs.size)
        assertEquals(listOf(Sentence(null, "Eins."), Sentence(null, "Zwei.")), paragraphs[0])
        assertEquals(listOf(Sentence(null, "Drei.")), paragraphs[1])
        assertFalse(Transcript.build(details).isSynced)
    }

    @Test
    fun `liest suche_json`() {
        val index = PodcastJson.parseSearchIndex(Fixtures.text("suche.json"))

        assertEquals(setOf("2026-12-17", "2026-12-16"), index.keys)
        assertEquals(2, index.getValue("2026-12-17").size)
        assertTrue(index.getValue("2026-12-17")[0].contains("Gemini Titanium"))
    }
}
