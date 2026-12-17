package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedParserTest {
    @Test
    fun `Feed liefert dieselben Folgen wie index_json`() {
        val fromFeed = FeedParser.parse(Fixtures.text("feed.xml"))
        val fromIndex = PodcastJson.parseIndex(Fixtures.text("index.json"))

        assertEquals(fromIndex.map { it.id }, fromFeed.map { it.id })
        assertEquals(fromIndex.map { it.audio }, fromFeed.map { it.audio })
        val first = fromFeed.first()
        assertEquals("Donnerstag, 17.12.2026", first.nice)
        assertEquals(fromIndex.first().topics, first.topics)
        assertEquals(fromIndex.first().topicsFull, first.topicsFull)
        assertEquals(1299.0, first.duration, 0.5)
        assertEquals("17.12.", first.short)
        assertEquals("https://computerhof.github.io/24h-ki-podcast/chapters/2026-12-17.json", first.chaptersUrl)
        // Der Feed kennt keine Kapitel-Zeiten: genau ein Kapitel ab Sekunde 0.
        assertEquals(1, first.chapters.size)
        assertEquals(0.0, first.chapters.single().start, 0.0)
    }

    @Test
    fun `liest Dauern in allen Schreibweisen`() {
        assertEquals(1299.0, FeedParser.duration("00:21:39"), 0.0)
        assertEquals(99.0, FeedParser.duration("1:39"), 0.0)
        assertEquals(42.0, FeedParser.duration("42"), 0.0)
        assertEquals(0.0, FeedParser.duration("kaputt"), 0.0)
        assertEquals(0.0, FeedParser.duration(""), 0.0)
    }

    @Test
    fun `ueberspringt Eintraege ohne Audio oder Datum`() {
        val xml = """
            <rss><channel>
              <item><title>Ohne Audio</title><guid>24h-ki-podcast-2026-01-01</guid></item>
              <item><title>Ohne Datum</title><guid>abc</guid><enclosure url="https://example.invalid/x.mp3"/></item>
              <item><title>Gut</title><guid>24h-ki-podcast-2026-01-03</guid><enclosure url="https://example.invalid/y.mp3"/></item>
            </channel></rss>
        """.trimIndent()

        val episodes = FeedParser.parse(xml)

        assertEquals(listOf("2026-01-03"), episodes.map { it.id })
        assertEquals("Gut", episodes.single().nice)
        assertTrue(episodes.single().topics.isEmpty())
    }

    @Test
    fun `kaputtes XML ist ein Formatfehler`() {
        assertThrows(PodcastFormatException::class.java) { FeedParser.parse("{\"kein\":\"xml\"}") }
    }
}
