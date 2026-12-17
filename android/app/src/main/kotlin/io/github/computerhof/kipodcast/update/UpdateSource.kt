package io.github.computerhof.kipodcast.update

import io.github.computerhof.kipodcast.core.AppRelease
import io.github.computerhof.kipodcast.core.AppUpdate
import io.github.computerhof.kipodcast.core.PodcastFormatException
import io.github.computerhof.kipodcast.core.SemVer
import io.github.computerhof.kipodcast.data.Http
import io.github.computerhof.kipodcast.data.HttpStatusException
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection

/**
 * Woher neue App-Versionen kommen. Der Updater kennt nur diese Schnittstelle; eine andere
 * Verteilung (eigener Server, anderes Repository) ist eine neue Implementierung.
 */
interface UpdateSource {
    /**
     * Veröffentlichte App-Versionen, die neuer als [newerThan] sind und APK samt Prüfsumme anbieten.
     * Es genügt, die höchste solche Version zu liefern.
     */
    @Throws(IOException::class)
    suspend fun releases(newerThan: SemVer): List<AppRelease>

    /** Inhalt der Prüfsummen-Datei (`<sha256>  24h-ki-podcast.apk`). */
    @Throws(IOException::class)
    suspend fun checksum(release: AppRelease): String

    @Throws(IOException::class)
    suspend fun download(release: AppRelease, target: File, onProgress: (loaded: Long, total: Long) -> Unit)

    /**
     * Adresse, unter der der Nutzer die neueste APK selbst im Browser laden kann – der Ausweg, wenn
     * die Installation aus der App heraus nicht gelingt.
     */
    val manualDownloadUrl: String
}

/**
 * Liest die öffentlichen Releases des Repositorys über die GitHub-API – ohne Konto und ohne Token.
 *
 * Gefragt wird zuerst nach den Tags `app-v…` und dann gezielt nach dem Release des höchsten neueren
 * Tags. Die allgemeine Release-Liste taugt dafür nicht: Dort stehen auch die täglichen
 * Folgen-Releases (`ep-…`), und eine App-Version rutscht nach wenigen Wochen von der ersten Seite.
 */
class GitHubUpdateSource(
    private val http: Http,
    private val repository: String = DEFAULT_REPOSITORY,
) : UpdateSource {
    private val api = "https://api.github.com/repos/$repository"
    private val headers = mapOf("Accept" to "application/vnd.github+json", "X-GitHub-Api-Version" to "2022-11-28")

    override suspend fun releases(newerThan: SemVer): List<AppRelease> {
        try {
            val refs = http.getText("$api/git/matching-refs/tags/${AppUpdate.TAG_PREFIX}", MAX_JSON_BYTES, headers)
            val candidates = AppUpdate.parseTagRefs(refs)
                .filter { tag -> AppUpdate.versionOfTag(tag)?.let { it > newerThan } == true }
                .take(MAX_CANDIDATES)
            for (tag in candidates) {
                val text = try {
                    http.getText("$api/releases/tags/$tag", MAX_JSON_BYTES, headers)
                } catch (e: HttpStatusException) {
                    // Tag ohne Release (z. B. die APK wird gerade erst gebaut): die nächstältere Version versuchen.
                    if (e.code == HttpURLConnection.HTTP_NOT_FOUND) continue else throw e
                }
                val release = AppUpdate.parseRelease(text, "https://github.com/$repository/releases/download/")
                if (release != null) return listOf(release)
            }
            return emptyList()
        } catch (e: PodcastFormatException) {
            throw IOException(e.message, e)
        }
    }

    override val manualDownloadUrl: String = "https://github.com/$repository/releases/latest/download/${AppUpdate.APK_NAME}"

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
        private const val MAX_JSON_BYTES = 2 * 1024 * 1024

        /** So viele der höchsten neueren Tags werden nach einem fertigen Release gefragt. */
        private const val MAX_CANDIDATES = 3
    }
}
