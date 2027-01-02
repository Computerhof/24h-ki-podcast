package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Der Vertrag mit dem Nachtlauf: Format und welche Kapitel einen Knopf haben. */
class TopicWishTest {
    @Test
    fun `das Format ist auf das Zeichen genau festgelegt`() {
        assertEquals("""{"v":1,"folge":"2027-01-01","kapitel":8}""", TopicWish("2027-01-01", 8).encode())
    }

    @Test
    fun `gelesen wird, was geschrieben wurde`() {
        val wish = TopicWish("2026-12-17", 3)
        assertEquals(wish, TopicWish.parse(wish.encode()))
        assertEquals(wish, TopicWish.parse(""" { "kapitel": 3, "folge": "2026-12-17", "v": 1 } """))
    }

    @Test
    fun `alles andere ist kein Wunsch`() {
        for (text in listOf(
            "", "Hallo", "[]", "1", "null",
            """{"v":1,"folge":"2027-01-01"}""",
            """{"v":1,"folge":"2027-01-01","kapitel":8,"text":"frei"}""",
            """{"v":2,"folge":"2027-01-01","kapitel":8}""",
            """{"v":"1","folge":"2027-01-01","kapitel":8}""",
            """{"v":1,"folge":"2027-02-30","kapitel":8}""",
            """{"v":1,"folge":"01.01.2027","kapitel":8}""",
            """{"v":1,"folge":20270101,"kapitel":8}""",
            """{"v":1,"folge":"2027-01-01","kapitel":0}""",
            """{"v":1,"folge":"2027-01-01","kapitel":-1}""",
            """{"v":1,"folge":"2027-01-01","kapitel":1.5}""",
            """{"v":1,"folge":"2027-01-01","kapitel":"8"}""",
        )) {
            assertNull(text, TopicWish.parse(text))
        }
    }

    private fun episode(vararg titles: String, id: String = "2027-01-01") =
        Episode(id = id, chapters = titles.mapIndexed { index, title -> Chapter(title, index * 60.0) })

    @Test
    fun `kein Knopf für Kapitel 0, Intro und Ausblick`() {
        val episode = episode("Thema ganz vorn", "Modelle", "Ausblick & Merksätze", "Intro & Überblick", "Chips")
        assertEquals(
            listOf(null, TopicWish("2027-01-01", 1), null, null, TopicWish("2027-01-01", 4)),
            episode.chapters.indices.map { TopicWish.of(episode, it) },
        )
        assertNull(TopicWish.of(episode, -1))
        assertNull(TopicWish.of(episode, 5))
        assertNotNull("Nur am Anfang des Titels", TopicWish.of(episode("Intro", "Der Ausblick von Nvidia"), 1))
        assertNull("Kennung ist kein Datum", TopicWish.of(episode("Intro", "Chips", id = "sonderfolge"), 1))
    }

    @Test
    fun `in den echten Folgen hat jedes Thema einen Knopf, Intro und Ausblick nicht`() {
        val episodes = PodcastJson.parseIndex(Fixtures.text("index.json"))
        for (episode in episodes) {
            val offered = episode.chapters.indices.filter { TopicWish.of(episode, it) != null }
            val expected = episode.chapters.indices.filterNot {
                it == 0 || episode.chapters[it].title.startsWith("Ausblick") || episode.chapters[it].title.startsWith("Intro")
            }
            assertEquals(episode.id, expected, offered)
        }
    }
}
