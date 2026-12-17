package io.github.computerhof.kipodcast.core

import java.io.InputStream
import java.security.MessageDigest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Version nach SemVer (`Major.Minor.Patch`); Zusätze wie `-debug` oder `+build` zählen nicht mit. */
data class SemVer(val major: Int, val minor: Int, val patch: Int) : Comparable<SemVer> {
    override fun compareTo(other: SemVer): Int =
        compareValuesBy(this, other, SemVer::major, SemVer::minor, SemVer::patch)

    override fun toString(): String = "$major.$minor.$patch"

    /** Der `versionCode` der App ergibt sich aus der Version: 1.2.3 wird 10203 (siehe `app/build.gradle.kts`). */
    val versionCode: Long get() = major * 10_000L + minor * 100L + patch

    companion object {
        private val pattern = Regex("""v?(\d{1,4})\.(\d{1,2})\.(\d{1,2})(?:[-+][0-9A-Za-z.+-]*)?""")

        fun parse(text: String): SemVer? {
            val match = pattern.matchEntire(text.trim()) ?: return null
            val (major, minor, patch) = match.destructured
            return SemVer(major.toInt(), minor.toInt(), patch.toInt())
        }
    }
}

/** Eine veröffentlichte App-Version samt Download-Adressen. */
data class AppRelease(
    val version: SemVer,
    val tag: String,
    /** Release-Text (Auszug aus dem CHANGELOG). */
    val notes: String,
    val apkUrl: String,
    val checksumUrl: String,
    val apkSize: Long,
)

/** Regeln des Selbst-Updaters: welche Releases zählen, was neuer ist, ob die Prüfsumme stimmt. */
object AppUpdate {
    /** Nur Releases mit diesem Tag-Anfang sind App-Versionen; `ep-…` sind Folgen. */
    const val TAG_PREFIX = "app-v"
    const val APK_NAME = "24h-ki-podcast.apk"
    const val CHECKSUM_NAME = "$APK_NAME.sha256"

    /** Größer wird die APK nie; alles darüber wird nicht geladen. */
    const val MAX_APK_BYTES = 200L * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class ReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val body: String? = null,
        val assets: List<AssetDto> = emptyList(),
    )

    @Serializable
    private data class AssetDto(
        val name: String = "",
        @SerialName("browser_download_url") val url: String = "",
        val size: Long = 0,
    )

    @Serializable
    private data class RefDto(val ref: String = "")

    /** Version aus einem Tag wie `app-v1.2.3`, sonst `null` (z. B. für `ep-2026-12-17`). */
    fun versionOfTag(tag: String): SemVer? {
        if (!tag.startsWith(TAG_PREFIX)) return null
        return SemVer.parse(tag.removePrefix(TAG_PREFIX))?.takeIf { TAG_PREFIX + it == tag }
    }

    /**
     * Liest die Antwort von `GET /repos/…/git/matching-refs/tags/app-v`: alle Tags, die eine
     * App-Version bezeichnen, höchste Version zuerst. Anders als die Release-Liste hängt diese Abfrage
     * nicht davon ab, wie viele Folgen-Releases (`ep-…`) seit der letzten App-Version erschienen sind.
     */
    fun parseTagRefs(text: String): List<String> {
        val refs = decode<List<RefDto>>(text, "Tag-Liste")
        return refs.mapNotNull { ref ->
            val tag = ref.ref.removePrefix("refs/tags/")
            versionOfTag(tag)?.takeIf { ref.ref.startsWith("refs/tags/") }?.let { it to tag }
        }.sortedByDescending { it.first }.map { it.second }
    }

    /**
     * Liest die Antwort von `GET /repos/…/releases/tags/<tag>`. Ergebnis nur für eine veröffentlichte
     * App-Version (kein Entwurf, keine Vorabversion), die APK und Prüfsumme anbietet – und zwar unter
     * [downloadPrefix], also im erwarteten Repository. Sonst `null`.
     */
    fun parseRelease(text: String, downloadPrefix: String): AppRelease? {
        val release = decode<ReleaseDto>(text, "Release")
        if (release.draft || release.prerelease) return null
        val version = versionOfTag(release.tagName) ?: return null
        val expected = downloadPrefix + release.tagName + "/"
        val apk = release.assets.firstOrNull { it.name == APK_NAME && it.url == expected + APK_NAME }
        val checksum = release.assets.firstOrNull { it.name == CHECKSUM_NAME && it.url == expected + CHECKSUM_NAME }
        if (apk == null || checksum == null || apk.size !in 1..MAX_APK_BYTES) return null
        return AppRelease(version, release.tagName, release.body.orEmpty().trim(), apk.url, checksum.url, apk.size)
    }

    private inline fun <reified T> decode(text: String, what: String): T = try {
        json.decodeFromString<T>(text)
    } catch (e: SerializationException) {
        throw PodcastFormatException("$what nicht lesbar", e)
    } catch (e: IllegalArgumentException) {
        throw PodcastFormatException("$what nicht lesbar", e)
    }

    /** Die höchste Version, die neuer ist als die installierte; sonst `null`. */
    fun newest(releases: List<AppRelease>, installed: SemVer): AppRelease? =
        releases.filter { it.version > installed }.maxByOrNull { it.version }

    /**
     * Liest die Prüfsumme aus dem Inhalt der `.sha256`-Datei (Format von `sha256sum`:
     * `<64 Hex-Zeichen>  dateiname`). Ein anderer Dateiname als die APK gilt als Fehler.
     */
    fun parseChecksum(text: String): String? {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return null
        val parts = line.split(Regex("\\s+"), limit = 2)
        val hash = parts[0].lowercase()
        if (hash.length != 64 || hash.any { it !in "0123456789abcdef" }) return null
        val name = parts.getOrNull(1)?.removePrefix("*")
        if (name != null && name != APK_NAME) return null
        return hash
    }

    /** SHA-256 des Datenstroms als Hex-Text (Kleinbuchstaben). Der Strom wird nicht geschlossen. */
    fun sha256(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Stimmt der Datenstrom mit der Prüfsummen-Datei überein? */
    fun matchesChecksum(checksumFile: String, input: InputStream): Boolean {
        val expected = parseChecksum(checksumFile) ?: return false
        return MessageDigest.isEqual(expected.toByteArray(), sha256(input).toByteArray())
    }

    /** Kürzt den Release-Text für die Benachrichtigung: höchstens [maxLines] Zeilen ohne Markdown-Zeichen. */
    fun shortNotes(notes: String, maxLines: Int = 6): String =
        notes.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.removePrefix("- ").removePrefix("* ").replace("**", "").replace("`", "") }
            .take(maxLines)
            .joinToString("\n") { "• $it" }

    /** Die Suche nach Updates läuft im Hintergrund höchstens einmal am Tag von selbst. */
    const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L

    /** Beim Öffnen der App wird ebenfalls gesucht, aber nicht öfter als einmal pro Stunde. */
    const val START_CHECK_INTERVAL_MS = 60 * 60 * 1000L

    fun shouldCheck(nowMs: Long, lastCheckMs: Long, intervalMs: Long = CHECK_INTERVAL_MS): Boolean =
        lastCheckMs <= 0 || nowMs < lastCheckMs || nowMs - lastCheckMs >= intervalMs
}
