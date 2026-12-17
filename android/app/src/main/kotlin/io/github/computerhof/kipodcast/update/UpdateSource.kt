package io.github.computerhof.kipodcast.update

import io.github.computerhof.kipodcast.core.AppRelease
import io.github.computerhof.kipodcast.core.AppUpdate
import io.github.computerhof.kipodcast.core.PodcastFormatException
import io.github.computerhof.kipodcast.data.Http
import java.io.File
import java.io.IOException

/**
 * Woher neue App-Versionen kommen. Der Updater kennt nur diese Schnittstelle; eine andere
 * Verteilung (eigener Server, anderes Repository) ist eine neue Implementierung.
 */
interface UpdateSource {
    /** Veröffentlichte App-Versionen, die APK und Prüfsumme anbieten. */
    @Throws(IOException::class)
    suspend fun releases(): List<AppRelease>

    /** Inhalt der Prüfsummen-Datei (`<sha256>  24h-ki-podcast.apk`). */
    @Throws(IOException::class)
    suspend fun checksum(release: AppRelease): String

    @Throws(IOException::class)
    suspend fun download(release: AppRelease, target: File, onProgress: (loaded: Long, total: Long) -> Unit)
}

/**
 * Liest die öffentlichen Releases des Repositorys über die GitHub-API – ohne Konto und ohne Token.
 * Es zählen nur Tags `app-v…`; die Folgen-Releases (`ep-…`) werden übergangen.
 */
class GitHubUpdateSource(
    private val http: Http,
    private val repository: String = DEFAULT_REPOSITORY,
) : UpdateSource {

    override suspend fun releases(): List<AppRelease> {
        val text = http.getText(
            "https://api.github.com/repos/$repository/releases?per_page=20",
            maxBytes = 4 * 1024 * 1024,
            headers = mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28"),
        )
        return try {
            AppUpdate.parseReleases(text, "https://github.com/$repository/releases/download/")
        } catch (e: PodcastFormatException) {
            throw IOException(e.message, e)
        }
    }

    override suspend fun checksum(release: AppRelease): String = http.getText(release.checksumUrl, maxBytes = 1024)

    override suspend fun download(release: AppRelease, target: File, onProgress: (Long, Long) -> Unit) {
        // Die API nennt die Größe der APK; mehr als das wird nicht angenommen.
        http.download(release.apkUrl, target, maxBytes = release.apkSize, onProgress = onProgress)
        if (target.length() != release.apkSize) {
            target.delete()
            throw IOException("APK hat nicht die angekündigte Größe")
        }
    }

    companion object {
        const val DEFAULT_REPOSITORY = "Computerhof/24h-ki-podcast"
    }
}
