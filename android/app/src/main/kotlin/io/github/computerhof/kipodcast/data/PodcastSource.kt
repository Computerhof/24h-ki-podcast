package io.github.computerhof.kipodcast.data

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val userAgent: String = "24h-KI-Podcast-Android",
) : PodcastSource {

    override suspend fun fetch(path: String, etag: String?): Fetched? = withContext(Dispatchers.IO) {
        val connection = open(baseUrl + path)
        try {
            if (etag != null) connection.setRequestProperty("If-None-Match", etag)
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> null
                in 200..299 -> {
                    val text = connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                    Fetched(text, connection.getHeaderField("ETag"))
                }
                else -> throw IOException("HTTP $code für $path")
            }
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(url: String, target: File, onProgress: (Long, Long) -> Unit) =
        withContext(Dispatchers.IO) {
            if (!url.startsWith("https://")) throw IOException("Nur HTTPS ist erlaubt")
            val part = File(target.parentFile, target.name + ".part")
            target.parentFile?.mkdirs()
            val connection = open(url)
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("HTTP $code beim Download")
                val total = connection.contentLengthLong
                var loaded = 0L
                connection.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            loaded += read
                            onProgress(loaded, total)
                        }
                    }
                }
                if (total > 0 && loaded != total) throw IOException("Download unvollständig")
                if (loaded == 0L) throw IOException("Leere Datei")
                // Erst nach vollständigem Download umbenennen: nie eine halbe Datei abspielen.
                if (!part.renameTo(target)) throw IOException("Datei lässt sich nicht speichern")
            } finally {
                connection.disconnect()
                part.delete()
            }
        }

    private fun open(url: String): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", userAgent)
        return connection
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://computerhof.github.io/24h-ki-podcast/"
    }
}
