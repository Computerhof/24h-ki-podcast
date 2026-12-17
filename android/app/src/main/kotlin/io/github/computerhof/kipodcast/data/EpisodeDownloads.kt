package io.github.computerhof.kipodcast.data

import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.SyncRules
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Heruntergeladene Audiodateien für die Wiedergabe ohne Netz. */
interface EpisodeDownloads {
    /** Kennungen aller vollständig geladenen Folgen. */
    val downloaded: StateFlow<Set<String>>

    /** Laufende Downloads mit Fortschritt 0..1. */
    val active: StateFlow<Map<String, Float>>

    /** Die lokale Datei einer Folge, falls vollständig vorhanden. */
    fun file(id: String): File?

    fun list(): List<SyncRules.Download>

    /** Lädt die Folge herunter; kehrt sofort zurück, wenn sie schon da ist. */
    @Throws(IOException::class)
    suspend fun download(episode: Episode)

    fun delete(id: String)

    fun totalBytes(): Long
}

class FileEpisodeDownloads(
    private val directory: File,
    private val source: PodcastSource,
) : EpisodeDownloads {
    private val downloadedState = MutableStateFlow(scan())
    override val downloaded: StateFlow<Set<String>> = downloadedState.asStateFlow()

    private val activeState = MutableStateFlow<Map<String, Float>>(emptyMap())
    override val active: StateFlow<Map<String, Float>> = activeState.asStateFlow()

    // Immer nur ein Download zur selben Zeit: schont das Netz und verhindert doppeltes Laden.
    private val mutex = Mutex()

    private fun target(id: String) = File(directory, "$id$SUFFIX")

    private fun files(): List<File> =
        directory.listFiles { file -> file.isFile && file.name.endsWith(SUFFIX) }?.toList().orEmpty()

    private fun scan(): Set<String> {
        // Reste abgebrochener Downloads wegräumen.
        directory.listFiles { file -> file.name.endsWith(".part") }?.forEach { it.delete() }
        return files().map { it.name.removeSuffix(SUFFIX) }.toSet()
    }

    override fun file(id: String): File? = target(id).takeIf { it.isFile && it.length() > 0 }

    override fun list(): List<SyncRules.Download> =
        files().map { SyncRules.Download(it.name.removeSuffix(SUFFIX), it.lastModified()) }

    override suspend fun download(episode: Episode) {
        val id = episode.id
        if (file(id) != null) return
        activeState.update { it + (id to 0f) }
        try {
            mutex.withLock {
                if (file(id) != null) return
                source.download(episode.audio, target(id)) { loaded, total ->
                    val fraction = if (total > 0) (loaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                    // Nur spürbare Schritte melden, sonst rechnet die Oberfläche ständig neu.
                    val known = activeState.value[id] ?: 0f
                    if (fraction - known >= 0.02f || fraction >= 1f) activeState.update { it + (id to fraction) }
                }
                downloadedState.update { it + id }
            }
        } finally {
            activeState.update { it - id }
        }
    }

    override fun delete(id: String) {
        target(id).delete()
        downloadedState.update { it - id }
    }

    override fun totalBytes(): Long = files().sumOf { it.length() }

    private companion object {
        const val SUFFIX = ".mp3"
    }
}
