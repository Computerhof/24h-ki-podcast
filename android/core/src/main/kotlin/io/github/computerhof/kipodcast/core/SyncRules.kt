package io.github.computerhof.kipodcast.core

import java.time.Instant
import java.time.ZoneId

/** Regeln für das Abfragen neuer Folgen, das Vorladen und das Aufräumen. */
object SyncRules {
    val PODCAST_ZONE: ZoneId = ZoneId.of("Europe/Berlin")

    /** Morgens erscheint die neue Folge; in diesem Fenster wird stündlich nachgesehen. */
    const val MORNING_FROM_HOUR = 5
    const val MORNING_UNTIL_HOUR = 9

    /** Außerhalb des Morgenfensters genügt eine Abfrage alle sechs Stunden. */
    const val OFF_PEAK_INTERVAL_MS = 6 * 60 * 60 * 1000L

    /** So viele der neuesten Folgen werden automatisch vorgeladen, solange sie nicht gehört sind. */
    const val AUTO_DOWNLOAD_WINDOW = 3

    const val DEFAULT_KEEP = 7

    /** Auswahl für „Folgen behalten“; 0 bedeutet: nie automatisch löschen. */
    val KEEP_CHOICES: List<Int> = listOf(3, 7, 14, 30, 0)

    /**
     * Soll der stündliche Hintergrundlauf jetzt wirklich den Index abfragen?
     * Zwischen 05:00 und 09:59 Uhr (Europe/Berlin) immer, sonst nur alle sechs Stunden.
     */
    fun shouldCheck(nowMs: Long, lastCheckMs: Long, zone: ZoneId = PODCAST_ZONE): Boolean {
        if (lastCheckMs <= 0 || nowMs < lastCheckMs) return true
        val hour = Instant.ofEpochMilli(nowMs).atZone(zone).hour
        if (hour in MORNING_FROM_HOUR..MORNING_UNTIL_HOUR) return true
        return nowMs - lastCheckMs >= OFF_PEAK_INTERVAL_MS
    }

    /**
     * Folgen, die seit dem letzten Stand dazugekommen sind (neueste zuerst).
     * Beim allerersten Lauf ([lastSeenId] ist `null`) gilt nichts als neu.
     */
    fun newEpisodes(episodes: List<Episode>, lastSeenId: String?): List<Episode> {
        if (lastSeenId.isNullOrEmpty()) return emptyList()
        return episodes.filter { it.id > lastSeenId }
    }

    /** Folgen, die automatisch vorgeladen werden sollen. */
    fun downloadCandidates(
        episodes: List<Episode>,
        progress: (String) -> Progress,
        downloaded: Set<String>,
        keep: Int,
    ): List<Episode> {
        val window = if (keep > 0) minOf(AUTO_DOWNLOAD_WINDOW, keep) else AUTO_DOWNLOAD_WINDOW
        return episodes.take(window).filter { it.id !in downloaded && !progress(it.id).done }
    }

    /** Ein heruntergeladenes Audio; [downloadedAtMs] ist der Zeitpunkt des Downloads. */
    data class Download(val id: String, val downloadedAtMs: Long)

    /**
     * Welche Downloads gelöscht werden: alles außer den [keep] zuletzt geladenen.
     * Geschützte Folgen (z. B. die gerade laufende) bleiben immer. [keep] ≤ 0 löscht nichts.
     */
    fun downloadsToDelete(downloads: List<Download>, keep: Int, protectedIds: Set<String>): Set<String> {
        if (keep <= 0) return emptySet()
        return downloads
            .sortedWith(compareByDescending<Download> { it.downloadedAtMs }.thenByDescending { it.id })
            .drop(keep)
            .map { it.id }
            .filterNot { it in protectedIds }
            .toSet()
    }
}
