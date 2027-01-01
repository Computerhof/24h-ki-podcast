package io.github.computerhof.kipodcast.data

import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.EpisodeDetails
import io.github.computerhof.kipodcast.core.FeedParser
import io.github.computerhof.kipodcast.core.PodcastFormatException
import io.github.computerhof.kipodcast.core.PodcastJson
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Folgenliste, Shownotes/Skript und Suchtext. Alles wird auf dem Gerät zwischengespeichert,
 * damit die App auch ohne Netz startet und heruntergeladene Folgen offline lesbar sind.
 */
class PodcastRepository(
    private val source: PodcastSource,
    private val cacheDir: File,
    private val settings: SettingsStore,
) {
    private val state = MutableStateFlow<List<Episode>>(emptyList())
    val episodes: StateFlow<List<Episode>> = state.asStateFlow()

    private val searchState = MutableStateFlow<Map<String, List<String>>?>(null)

    /** Inhalt von `suche.json`, sobald er geladen ist. */
    val searchIndex: StateFlow<Map<String, List<String>>?> = searchState.asStateFlow()

    /** Schützt Zwischenspeicher und Stand; wird nur kurz gehalten, nie während eines Netzabrufs. */
    private val mutex = Mutex()

    /** Reiht Abrufe der Folgenliste hintereinander, ohne das Lesen des Zwischenspeichers aufzuhalten. */
    private val refreshLock = Mutex()
    private var cacheLoaded = false

    private val indexFile get() = File(cacheDir, "index.json")
    private val searchFile get() = File(cacheDir, "suche.json")
    private fun detailsFile(id: String) = File(File(cacheDir, "folgen"), "$id.json")

    fun episode(id: String): Episode? = state.value.firstOrNull { it.id == id }

    /** Lädt einmalig die zwischengespeicherte Folgenliste. */
    suspend fun ensureLoaded(): List<Episode> = mutex.withLock {
        if (!cacheLoaded) {
            cacheLoaded = true
            val cached = readText(indexFile)?.let { runCatching { PodcastJson.parseIndex(it) }.getOrNull() }
            if (cached != null && state.value.isEmpty()) state.value = cached
            readText(searchFile)?.let { text ->
                runCatching { PodcastJson.parseSearchIndex(text) }.getOrNull()?.let { searchState.value = it }
            }
        }
        state.value
    }

    /**
     * Holt die Folgenliste neu. Primärquelle ist `index.json`; fehlt sie oder ist sie unlesbar,
     * dient `feed.xml` als Ersatz. Wirft [IOException], wenn beides scheitert.
     *
     * @return `true`, wenn sich die Liste geändert hat.
     */
    @Throws(IOException::class)
    suspend fun refresh(): Boolean = refreshLock.withLock {
        ensureLoaded()
        // Der Abruf läuft außerhalb von [mutex]: Bei schlechtem Netz dauert er bis zu zweimal 45 s, und so lange
        // müssen Abspielen (Android Auto setzt über ensureLoaded() fort), Widget und Downloads weiterlaufen.
        // Ohne Zwischenspeicher darf kein ETag gelten, sonst käme nur „unverändert“ zurück.
        val etag = mutex.withLock {
            settings.etag(ETAG_INDEX).takeIf { state.value.isNotEmpty() && indexFile.exists() }
        }
        val fresh: List<Episode> = try {
            val fetched = source.fetch("index.json", etag) ?: return@withLock false
            val parsed = PodcastJson.parseIndex(fetched.text)
            settings.setEtag(ETAG_INDEX, fetched.etag)
            parsed
        } catch (e: Exception) {
            if (e !is IOException && e !is PodcastFormatException) throw e
            fromFeed(e)
        }
        if (fresh.isEmpty()) throw IOException("Keine Folgen in der Antwort")
        mutex.withLock {
            writeText(indexFile, PodcastJson.encodeIndex(fresh))
            val changed = fresh != state.value
            state.value = fresh
            changed
        }
    }

    private suspend fun fromFeed(cause: Exception): List<Episode> {
        settings.setEtag(ETAG_INDEX, null)
        return try {
            val feed = source.fetch("feed.xml") ?: throw IOException("feed.xml nicht verfügbar")
            FeedParser.parse(feed.text)
        } catch (e: PodcastFormatException) {
            throw IOException("Weder index.json noch feed.xml lesbar", cause)
        } catch (e: IOException) {
            throw IOException("Weder index.json noch feed.xml erreichbar", cause)
        }
    }

    /**
     * Shownotes und Skript einer Folge. Zuerst aus dem Zwischenspeicher; nur wenn dort nichts liegt
     * (oder [refresh] gesetzt ist), wird geladen. `null`, wenn die Folge offline nicht vorliegt.
     */
    suspend fun details(id: String, refresh: Boolean = false): EpisodeDetails? {
        val file = detailsFile(id)
        if (!refresh) {
            readText(file)?.let { text ->
                runCatching { PodcastJson.parseDetails(text) }.getOrNull()?.let { return it }
            }
        }
        return try {
            val fetched = source.fetch("folgen/$id.json") ?: return null
            val parsed = PodcastJson.parseDetails(fetched.text)
            writeText(file, fetched.text)
            parsed
        } catch (e: IOException) {
            null
        } catch (e: PodcastFormatException) {
            null
        }
    }

    /** Liegen Shownotes und Skript der Folge schon auf dem Gerät? */
    fun hasDetails(id: String): Boolean = detailsFile(id).exists()

    /** Lädt `suche.json` neu, falls sie sich geändert hat. Fehler sind unkritisch (Suche bleibt nutzbar). */
    suspend fun refreshSearchIndex() {
        try {
            val etag = settings.etag(ETAG_SEARCH).takeIf { searchState.value != null && searchFile.exists() }
            val fetched = source.fetch("suche.json", etag) ?: return
            searchState.value = PodcastJson.parseSearchIndex(fetched.text)
            writeText(searchFile, fetched.text)
            settings.setEtag(ETAG_SEARCH, fetched.etag)
        } catch (e: IOException) {
            // offline: der zwischengespeicherte Stand bleibt
        } catch (e: PodcastFormatException) {
            // unlesbar: der zwischengespeicherte Stand bleibt
        }
    }

    /** Entfernt Shownotes/Skripte von Folgen, die es nicht mehr gibt. */
    suspend fun pruneDetails(keepIds: Set<String>) = withContext(Dispatchers.IO) {
        File(cacheDir, "folgen").listFiles()?.forEach { file ->
            if (file.name.removeSuffix(".json") !in keepIds) file.delete()
        }
    }

    private suspend fun readText(file: File): String? = withContext(Dispatchers.IO) {
        try {
            if (file.exists()) file.readText() else null
        } catch (e: IOException) {
            null
        }
    }

    private suspend fun writeText(file: File, text: String) = withContext(Dispatchers.IO) {
        try {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(text)
            if (!temp.renameTo(file)) temp.delete()
        } catch (e: IOException) {
            // Der Zwischenspeicher ist nur eine Hilfe; ohne ihn lädt die App beim nächsten Mal neu.
        }
    }

    private companion object {
        const val ETAG_INDEX = "index"
        const val ETAG_SEARCH = "search"
    }
}
