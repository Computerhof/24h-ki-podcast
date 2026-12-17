package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseTreeTest {
    private val episodes = listOf("2026-12-17", "2026-12-16", "2026-11-30").map { Fixtures.episode(it) }
    private val state = mapOf("2026-12-17" to Progress(done = true), "2026-12-16" to Progress(400.0))
    private val tree = BrowseTree(episodes, { state[it] ?: Progress.NONE }, currentEpisodeId = "2026-12-16")

    @Test
    fun `Kennungen lassen sich lesen`() {
        assertEquals(MediaIds.Ref.Root, MediaIds.parse(MediaIds.ROOT))
        assertEquals(MediaIds.Ref.Month("2026-12"), MediaIds.parse(MediaIds.month("2026-12")))
        assertEquals(MediaIds.Ref.EpisodeRef("2026-12-17"), MediaIds.parse(MediaIds.episode("2026-12-17")))
        assertEquals(MediaIds.Ref.ChapterRef("2026-12-17", 3), MediaIds.parse(MediaIds.chapter("2026-12-17", 3)))
        assertEquals("2026-12-17", MediaIds.episodeIdOf("ch:2026-12-17:3"))
        assertEquals("2026-12-17", MediaIds.episodeIdOf("ep:2026-12-17"))
        assertNull(MediaIds.episodeIdOf(MediaIds.ARCHIVE))
        assertNull(MediaIds.parse("ch:2026-12-17:x"))
        assertNull(MediaIds.parse("ch:3"))
        assertNull(MediaIds.parse("ep:"))
        assertNull(MediaIds.parse("irgendwas"))
    }

    @Test
    fun `Wurzel hat vier Ordner`() {
        val root = tree.children(MediaIds.ROOT)!!

        assertEquals(
            listOf(MediaIds.LATEST, MediaIds.UNPLAYED, MediaIds.ARCHIVE, MediaIds.CHAPTERS),
            root.map { it.mediaId },
        )
        assertTrue(root.all { it is BrowseNode.Folder })
        assertEquals(listOf(3, 2, 3, 4), root.map { (it as BrowseNode.Folder).count })
    }

    @Test
    fun `Neueste und Ungehoert`() {
        assertEquals(
            listOf("ep:2026-12-17", "ep:2026-12-16", "ep:2026-11-30"),
            tree.children(MediaIds.LATEST)!!.map { it.mediaId },
        )
        // „Ungehört“ zeigt alles, was nicht fertig gehört ist, also auch Angefangenes.
        assertEquals(listOf("ep:2026-12-16", "ep:2026-11-30"), tree.children(MediaIds.UNPLAYED)!!.map { it.mediaId })
    }

    @Test
    fun `Archiv nach Monat`() {
        val months = tree.children(MediaIds.ARCHIVE)!!.map { it as BrowseNode.Folder }

        assertEquals(listOf("month:2026-12", "month:2026-11"), months.map { it.mediaId })
        assertEquals(listOf(2, 1), months.map { it.count })
        assertEquals(listOf("ep:2026-12-17", "ep:2026-12-16"), tree.children("month:2026-12")!!.map { it.mediaId })
        assertNull(tree.children("month:1999-01"))
    }

    @Test
    fun `Kapitel der laufenden Folge, sonst der neuesten`() {
        val chapters = tree.children(MediaIds.CHAPTERS)!!

        assertEquals(
            listOf("ch:2026-12-16:0", "ch:2026-12-16:1", "ch:2026-12-16:2", "ch:2026-12-16:3"),
            chapters.map { it.mediaId },
        )
        assertEquals("Modelle", (chapters[1] as BrowseNode.ChapterNode).chapter.title)

        val fresh = BrowseTree(episodes, { Progress.NONE })
        assertEquals("ch:2026-12-17:0", fresh.children(MediaIds.CHAPTERS)!!.first().mediaId)
        assertTrue(BrowseTree(emptyList(), { Progress.NONE }).children(MediaIds.CHAPTERS)!!.isEmpty())
    }

    @Test
    fun `unbekannte Ordner und Eintraege`() {
        assertNull(tree.children("ep:2026-12-17"))
        assertNull(tree.children("quatsch"))
        assertNull(tree.item("ep:1999-01-01"))
        assertNull(tree.item("ch:2026-12-17:99"))
        assertEquals("ep:2026-12-17", tree.item("ep:2026-12-17")?.mediaId)
        assertEquals("ch:2026-12-17:2", tree.item("ch:2026-12-17:2")?.mediaId)
        assertEquals(MediaIds.ARCHIVE, tree.item(MediaIds.ARCHIVE)?.mediaId)
    }

    @Test
    fun `Suche fuer Sprachbefehle`() {
        assertEquals(listOf("ep:2026-12-16"), tree.search("thema 2026-12-16").map { it.mediaId })
        assertTrue(tree.search("   ").isEmpty())
    }
}
