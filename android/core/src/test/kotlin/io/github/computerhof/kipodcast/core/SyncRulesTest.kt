package io.github.computerhof.kipodcast.core

import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRulesTest {
    private fun berlin(text: String): Long =
        ZonedDateTime.parse("$text[Europe/Berlin]").toInstant().toEpochMilli()

    private val hour = 60 * 60 * 1000L

    @Test
    fun `morgens wird stuendlich nachgesehen`() {
        val last = berlin("2026-12-17T05:10:00+01:00")

        assertTrue(SyncRules.shouldCheck(berlin("2026-12-17T06:10:00+01:00"), last))
        assertTrue(SyncRules.shouldCheck(berlin("2026-12-17T09:59:00+01:00"), last))
        // Sommerzeit: 05:30 Uhr Ortszeit liegt ebenfalls im Fenster.
        assertTrue(SyncRules.shouldCheck(berlin("2026-07-01T05:30:00+02:00"), berlin("2026-07-01T04:30:00+02:00")))
    }

    @Test
    fun `tagsueber genuegt alle sechs Stunden`() {
        val last = berlin("2026-12-17T09:30:00+01:00")

        assertFalse(SyncRules.shouldCheck(berlin("2026-12-17T10:30:00+01:00"), last))
        assertFalse(SyncRules.shouldCheck(last + 6 * hour - 1, last))
        assertTrue(SyncRules.shouldCheck(last + 6 * hour, last))
    }

    @Test
    fun `ohne frueheren Lauf wird immer nachgesehen`() {
        assertTrue(SyncRules.shouldCheck(berlin("2026-12-17T15:00:00+01:00"), 0))
        // Uhr wurde zurückgestellt
        assertTrue(SyncRules.shouldCheck(1_000, 2_000))
    }

    @Test
    fun `neue Folgen seit dem letzten Stand`() {
        val episodes = listOf("2026-12-17", "2026-12-16", "2026-12-15").map { Fixtures.episode(it) }

        assertEquals(listOf("2026-12-17", "2026-12-16"), SyncRules.newEpisodes(episodes, "2026-12-15").map { it.id })
        assertTrue(SyncRules.newEpisodes(episodes, "2026-12-17").isEmpty())
        // Erster Start: nichts ist „neu“, sonst käme sofort eine Benachrichtigung.
        assertTrue(SyncRules.newEpisodes(episodes, null).isEmpty())
    }

    @Test
    fun `laedt die neuesten nicht gehoerten Folgen vor`() {
        val episodes = listOf("2026-12-17", "2026-12-16", "2026-12-15", "2026-12-14").map { Fixtures.episode(it) }
        val progress: (String) -> Progress = { if (it == "2026-12-16") Progress(done = true) else Progress.NONE }

        val candidates = SyncRules.downloadCandidates(episodes, progress, downloaded = setOf("2026-12-15"), keep = 7)

        assertEquals(listOf("2026-12-17"), candidates.map { it.id })
        // Wer nur eine Folge behalten will, bekommt auch nur die neueste.
        assertEquals(
            listOf("2026-12-17"),
            SyncRules.downloadCandidates(episodes, { Progress.NONE }, emptySet(), keep = 1).map { it.id },
        )
        assertEquals(3, SyncRules.downloadCandidates(episodes, { Progress.NONE }, emptySet(), keep = 0).size)
    }

    @Test
    fun `raeumt alte Downloads auf und schont die laufende Folge`() {
        val downloads = listOf(
            SyncRules.Download("2026-12-17", 500),
            SyncRules.Download("2026-12-16", 400),
            SyncRules.Download("2026-12-15", 300),
            // Alte Folge, aber eben erst von Hand geladen: zählt als neuester Download.
            SyncRules.Download("2026-01-01", 900),
        )

        assertEquals(
            setOf("2026-12-16", "2026-12-15"),
            SyncRules.downloadsToDelete(downloads, keep = 2, protectedIds = emptySet()),
        )
        assertEquals(
            setOf("2026-12-15"),
            SyncRules.downloadsToDelete(downloads, keep = 2, protectedIds = setOf("2026-12-16")),
        )
        assertTrue(SyncRules.downloadsToDelete(downloads, keep = 7, protectedIds = emptySet()).isEmpty())
        assertTrue(SyncRules.downloadsToDelete(downloads, keep = 0, protectedIds = emptySet()).isEmpty())
    }
}
