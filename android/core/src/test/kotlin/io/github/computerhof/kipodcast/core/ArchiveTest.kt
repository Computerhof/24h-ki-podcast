package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveTest {
    private val episodes = listOf("2026-12-17", "2026-12-16", "2026-11-30", "2026-11-29").map { Fixtures.episode(it) }
    private val state = mapOf(
        "2026-12-16" to Progress(400.0),
        "2026-11-30" to Progress(done = true),
    )
    private val progress: (String) -> Progress = { state[it] ?: Progress.NONE }

    @Test
    fun `zaehlt Folgen je Zustand und die gehoerte Zeit`() {
        val counts = Archive.counts(episodes, progress)

        assertEquals(ArchiveCounts(all = 4, new = 2, started = 1, done = 1, heardSeconds = 1200.0), counts)
        assertEquals(2, counts.of(ArchiveFilter.NEW))
        assertEquals(4, counts.of(ArchiveFilter.ALL))
    }

    @Test
    fun `filtert nach Zustand`() {
        val archive = Archive(episodes)

        assertEquals(4, archive.filter(ArchiveFilter.ALL, "", progress).size)
        assertEquals(listOf("2026-12-17", "2026-11-29"), archive.filter(ArchiveFilter.NEW, "", progress).map { it.id })
        assertEquals(listOf("2026-12-16"), archive.filter(ArchiveFilter.STARTED, "", progress).map { it.id })
        assertEquals(listOf("2026-11-30"), archive.filter(ArchiveFilter.DONE, "", progress).map { it.id })
    }

    @Test
    fun `gruppiert nach Monaten in der gegebenen Reihenfolge`() {
        val groups = Archive.groupByMonth(episodes, progress)

        assertEquals(listOf("2026-12", "2026-11"), groups.map { it.key })
        assertEquals(12, groups[0].month)
        assertEquals(2026, groups[0].year)
        assertEquals(listOf(1, 1), groups.map { it.unplayed })
        assertEquals(listOf("2026-11-30", "2026-11-29"), groups[1].episodes.map { it.id })
    }

    @Test
    fun `Weiterhoeren nimmt die erste angefangene andere Folge`() {
        assertEquals("2026-12-16", Archive.resumeCandidate(episodes, "2026-12-17", progress)?.id)
        assertNull(Archive.resumeCandidate(episodes, "2026-12-16", progress))
    }

    @Test
    fun `Suche in den echten Daten - Themen, Kapitel, Datum und Quellentext`() {
        val real = PodcastJson.parseIndex(Fixtures.text("index.json"))
        val search = PodcastJson.parseSearchIndex(Fixtures.text("suche.json"))
        val archive = Archive(real, search)
        val none: (String) -> Progress = { Progress.NONE }

        // Akzent im Thema, ohne Akzent gesucht
        assertEquals(listOf("2026-12-17"), archive.filter(ArchiveFilter.ALL, "poincare", none).map { it.id })
        // Umlaut im Kapitel, ohne Umlaut gesucht; trifft beide Folgen
        assertEquals(2, archive.filter(ArchiveFilter.ALL, "uberblick", none).size)
        // Datum
        assertEquals(listOf("2026-12-16"), archive.filter(ArchiveFilter.ALL, "16.12.2026", none).map { it.id })
        // Mehrere Wörter müssen alle passen
        assertEquals(listOf("2026-12-16"), archive.filter(ArchiveFilter.ALL, "amd cuda", none).map { it.id })
        assertTrue(archive.filter(ArchiveFilter.ALL, "amd titanium quatsch", none).isEmpty())
        // Steht nur im Quellentext aus suche.json
        assertEquals(listOf("2026-12-17"), archive.filter(ArchiveFilter.ALL, "sec-bench", none).map { it.id })
        assertTrue(Archive(real, null).filter(ArchiveFilter.ALL, "sec-bench", none).isEmpty())

        val snippet = archive.snippet(real.first(), TextSearch.tokens("sec-bench"))
        assertNotNull(snippet)
        assertTrue(snippet!!.text.contains("SEC-bench"))
        assertEquals("SEC-bench", snippet.text.substring(snippet.highlights.first()))
    }
}
