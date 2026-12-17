package io.github.computerhof.kipodcast.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Die Gegenstelle hat mit einem Fehlerstatus geantwortet (z. B. 404). */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/**
 * Kleinster gemeinsamer HTTP-Zugriff der App: nur HTTPS, nur GET, keine Cookies, kein Konto.
 * Jede Antwort hat eine Obergrenze, damit eine fehlerhafte Gegenstelle den Speicher nicht füllt.
 */
class Http(private val userAgent: String) {

    @Throws(IOException::class)
    fun open(url: String, headers: Map<String, String> = emptyMap()): HttpURLConnection {
        if (!url.startsWith("https://")) throw IOException("Nur HTTPS ist erlaubt")
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", userAgent)
        for ((name, value) in headers) connection.setRequestProperty(name, value)
        return connection
    }

    /** Liest die Antwort als Text; bricht ab, wenn sie größer als [maxBytes] ist. */
    @Throws(IOException::class)
    fun readText(connection: HttpURLConnection, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        connection.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > maxBytes) throw IOException("Antwort zu groß")
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /** Text einer Adresse, höchstens [maxBytes] groß. */
    @Throws(IOException::class)
    suspend fun getText(url: String, maxBytes: Int, headers: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val connection = open(url, headers)
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw HttpStatusException(code)
                readText(connection, maxBytes)
            } finally {
                connection.disconnect()
            }
        }

    /**
     * Lädt eine Datei vollständig nach [target]. Geschrieben wird zuerst in eine `.part`-Datei und erst
     * nach vollständigem Download umbenannt: Es gibt nie eine halbe Datei unter dem Zielnamen.
     */
    @Throws(IOException::class)
    suspend fun download(url: String, target: File, maxBytes: Long, onProgress: (loaded: Long, total: Long) -> Unit) =
        withContext(Dispatchers.IO) {
            val part = File(target.parentFile, target.name + ".part")
            target.parentFile?.mkdirs()
            val connection = open(url)
            try {
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("HTTP $code beim Download")
                val total = connection.contentLengthLong
                if (total > maxBytes) throw IOException("Datei zu groß")
                var loaded = 0L
                connection.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            loaded += read
                            if (loaded > maxBytes) throw IOException("Datei zu groß")
                            output.write(buffer, 0, read)
                            onProgress(loaded, total)
                        }
                    }
                }
                if (total > 0 && loaded != total) throw IOException("Download unvollständig")
                if (loaded == 0L) throw IOException("Leere Datei")
                if (!part.renameTo(target)) throw IOException("Datei lässt sich nicht speichern")
            } finally {
                connection.disconnect()
                part.delete()
            }
        }
}
