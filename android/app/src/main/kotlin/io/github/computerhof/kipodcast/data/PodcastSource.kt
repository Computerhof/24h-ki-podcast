package io.github.computerhof.kipodcast.data

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Antwort auf eine Textabfrage; [etag] dient der nächsten bedingten Abfrage. */
data class Fetched(val text: String, val etag: String?)

/**
 * Eingangsquelle der App: die öffentlich lesbaren Dateien der Podcast-Seite.
 * Die Fachlogik kennt nur diese Schnittstelle; eine andere Quelle ist eine neue Implementierung.
 */
interface PodcastSource {
    /**
     * Lädt eine Textdatei relativ zur Podcast-Seite (z. B. `index.json`).
     * Gibt `null` zurück, wenn sich die Datei seit [etag] nicht geändert hat.
     */
    @Throws(IOException::class)
    suspend fun fetch(path: String, etag: String? = null): Fetched?

    /** Lädt eine Datei (Audio) vollständig nach [target]; [onProgress] bekommt geladene und gesamte Bytes. */
    @Throws(IOException::class)
    suspend fun download(url: String, target: File, onProgress: (loaded: Long, total: Long) -> Unit)
}

/** Liest über HTTPS von GitHub Pages. Kein Konto, keine Cookies, nur GET. */
class HttpPodcastSource(
    private val http: Http,
    private val baseUrl: String = DEFAULT_BASE_URL,
) : PodcastSource {

    override suspend fun fetch(path: String, etag: String?): Fetched? = withContext(Dispatchers.IO) {
        val connection = http.open(baseUrl + path, if (etag != null) mapOf("If-None-Match" to etag) else emptyMap())
        try {
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> null
                in 200..299 -> Fetched(http.readText(connection, MAX_TEXT_BYTES), connection.getHeaderField("ETag"))
                else -> throw IOException("HTTP $code für $path")
            }
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(url: String, target: File, onProgress: (Long, Long) -> Unit) =
        http.download(url, target, MAX_AUDIO_BYTES, onProgress)

    companion object {
        const val DEFAULT_BASE_URL = "https://computerhof.github.io/24h-ki-podcast/"

        /** Obergrenzen: Textdateien (Index, Skript, Suchtext) und eine Folge als MP3. */
        private const val MAX_TEXT_BYTES = 32 * 1024 * 1024
        private const val MAX_AUDIO_BYTES = 500L * 1024 * 1024
    }
}
