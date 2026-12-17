package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateTest {
    private val prefix = "https://github.com/Computerhof/24h-ki-podcast/releases/download/"

    private fun release(
        tag: String,
        draft: Boolean = false,
        prerelease: Boolean = false,
        assets: List<String> = listOf(AppUpdate.APK_NAME, AppUpdate.CHECKSUM_NAME),
        base: String = prefix,
        size: Long = 12_345_678,
        body: String = "### Neu\\n- Erste Version",
    ): String {
        val assetJson = assets.joinToString(",") { name ->
            """{"name":"$name","browser_download_url":"$base$tag/$name","size":$size,"state":"uploaded"}"""
        }
        return """{"tag_name":"$tag","draft":$draft,"prerelease":$prerelease,"body":"$body","unknown":1,"assets":[$assetJson]}"""
    }

    private fun parse(vararg releases: String) = AppUpdate.parseReleases("[" + releases.joinToString(",") + "]", prefix)

    // ---------- SemVer ----------

    @Test
    fun `liest Versionen mit und ohne Zusatz`() {
        assertEquals(SemVer(0, 1, 0), SemVer.parse("0.1.0"))
        assertEquals(SemVer(1, 12, 3), SemVer.parse("v1.12.3"))
        assertEquals(SemVer(0, 1, 0), SemVer.parse("0.1.0-debug"))
        assertEquals(SemVer(2, 0, 1), SemVer.parse(" 2.0.1+5 "))
    }

    @Test
    fun `lehnt alles ab, was keine Version ist`() {
        for (text in listOf("", "1.2", "1.2.3.4", "a.b.c", "1.2.x", "2026-12-17", "1.2.100", "-1.2.3")) {
            assertNull(text, SemVer.parse(text))
        }
    }

    @Test
    fun `vergleicht Zahlen und nicht Zeichenfolgen`() {
        assertTrue(SemVer(0, 10, 0) > SemVer(0, 9, 9))
        assertTrue(SemVer(1, 0, 0) > SemVer(0, 99, 99))
        assertTrue(SemVer(0, 1, 10) > SemVer(0, 1, 9))
        assertEquals(0, SemVer(1, 2, 3).compareTo(SemVer(1, 2, 3)))
    }

    @Test
    fun `versionCode waechst mit der Version`() {
        assertEquals(100L, SemVer(0, 1, 0).versionCode)
        assertEquals(10_203L, SemVer(1, 2, 3).versionCode)
        assertTrue(SemVer(1, 0, 0).versionCode > SemVer(0, 99, 99).versionCode)
    }

    // ---------- Tag-Filter ----------

    @Test
    fun `nur app-v Tags sind App-Versionen`() {
        assertEquals(SemVer(1, 2, 3), AppUpdate.versionOfTag("app-v1.2.3"))
        assertNull(AppUpdate.versionOfTag("ep-2026-12-17"))
        assertNull(AppUpdate.versionOfTag("v1.2.3"))
        assertNull(AppUpdate.versionOfTag("app-1.2.3"))
        assertNull(AppUpdate.versionOfTag("APP-v1.2.3"))
    }

    @Test
    fun `Tags mit Zusatz oder fuehrenden Nullen zaehlen nicht`() {
        assertNull(AppUpdate.versionOfTag("app-v1.2.3-rc1"))
        assertNull(AppUpdate.versionOfTag("app-v01.2.3"))
        assertNull(AppUpdate.versionOfTag("app-v1.2"))
        assertNull(AppUpdate.versionOfTag("app-vv1.2.3"))
    }

    // ---------- Release-Liste ----------

    @Test
    fun `uebernimmt nur veroeffentlichte App-Versionen mit APK und Pruefsumme`() {
        val releases = parse(
            release("ep-2026-12-17", assets = listOf("folge-2026-12-17.mp3")),
            release("app-v0.2.0"),
            release("app-v0.3.0", draft = true),
            release("app-v0.4.0", prerelease = true),
            release("app-v0.5.0", assets = listOf(AppUpdate.APK_NAME)),
            release("app-v0.1.0"),
        )
        assertEquals(listOf(SemVer(0, 2, 0), SemVer(0, 1, 0)), releases.map { it.version })
        val first = releases.first()
        assertEquals("app-v0.2.0", first.tag)
        assertEquals(prefix + "app-v0.2.0/24h-ki-podcast.apk", first.apkUrl)
        assertEquals(prefix + "app-v0.2.0/24h-ki-podcast.apk.sha256", first.checksumUrl)
        assertEquals(12_345_678L, first.apkSize)
        assertEquals("### Neu\n- Erste Version", first.notes)
    }

    @Test
    fun `verwirft Downloads aus einem anderen Repository`() {
        assertTrue(parse(release("app-v9.9.9", base = "https://github.com/jemand/anderes/releases/download/")).isEmpty())
        assertTrue(parse(release("app-v9.9.9", base = "http://github.com/Computerhof/24h-ki-podcast/releases/download/")).isEmpty())
        assertTrue(parse(release("app-v9.9.9", base = "https://example.org/x/")).isEmpty())
    }

    @Test
    fun `verwirft leere und uebergrosse APKs`() {
        assertTrue(parse(release("app-v1.0.0", size = 0)).isEmpty())
        assertTrue(parse(release("app-v1.0.0", size = AppUpdate.MAX_APK_BYTES + 1)).isEmpty())
    }

    @Test
    fun `unlesbare Antwort wird als Formatfehler gemeldet`() {
        assertThrows(PodcastFormatException::class.java) { AppUpdate.parseReleases("{\"message\":\"rate limit\"}", prefix) }
        assertThrows(PodcastFormatException::class.java) { AppUpdate.parseReleases("<html>", prefix) }
        assertTrue(AppUpdate.parseReleases("[]", prefix).isEmpty())
    }

    @Test
    fun `waehlt die hoechste neuere Version`() {
        val releases = parse(release("app-v0.9.0"), release("app-v0.10.0"), release("app-v0.2.0"))
        assertEquals(SemVer(0, 10, 0), AppUpdate.newest(releases, SemVer(0, 1, 0))?.version)
        assertEquals(SemVer(0, 10, 0), AppUpdate.newest(releases, SemVer(0, 9, 0))?.version)
        assertNull(AppUpdate.newest(releases, SemVer(0, 10, 0)))
        assertNull(AppUpdate.newest(releases, SemVer(1, 0, 0)))
        assertNull(AppUpdate.newest(emptyList(), SemVer(0, 1, 0)))
    }

    // ---------- Prüfsumme ----------

    private val abcHash = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test
    fun `liest die Pruefsumme im Format von sha256sum`() {
        assertEquals(abcHash, AppUpdate.parseChecksum("$abcHash  24h-ki-podcast.apk\n"))
        assertEquals(abcHash, AppUpdate.parseChecksum("$abcHash *24h-ki-podcast.apk"))
        assertEquals(abcHash, AppUpdate.parseChecksum(abcHash.uppercase()))
        assertEquals(abcHash, AppUpdate.parseChecksum("\n  $abcHash\r\n"))
    }

    @Test
    fun `lehnt kaputte Pruefsummen ab`() {
        assertNull(AppUpdate.parseChecksum(""))
        assertNull(AppUpdate.parseChecksum(abcHash.dropLast(1)))
        assertNull(AppUpdate.parseChecksum(abcHash.dropLast(1) + "g"))
        assertNull(AppUpdate.parseChecksum("$abcHash  andere-datei.apk"))
        assertNull(AppUpdate.parseChecksum("Not Found"))
    }

    @Test
    fun `berechnet SHA-256`() {
        assertEquals(abcHash, AppUpdate.sha256("abc".byteInputStream()))
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            AppUpdate.sha256(ByteArray(0).inputStream()),
        )
    }

    @Test
    fun `Datei passt nur zur richtigen Pruefsumme`() {
        assertTrue(AppUpdate.matchesChecksum("$abcHash  24h-ki-podcast.apk", "abc".byteInputStream()))
        assertFalse(AppUpdate.matchesChecksum("$abcHash  24h-ki-podcast.apk", "abd".byteInputStream()))
        assertFalse(AppUpdate.matchesChecksum("kaputt", "abc".byteInputStream()))
        assertFalse(AppUpdate.matchesChecksum("", "abc".byteInputStream()))
    }

    // ---------- Sonstiges ----------

    @Test
    fun `kuerzt den Release-Text fuer die Benachrichtigung`() {
        val notes = "### Neu\n\n- **Selbst-Updater** über GitHub\n- `Android Auto`\n\n### Behoben\n* Absturz\n"
        assertEquals("• Selbst-Updater über GitHub\n• Android Auto\n• Absturz", AppUpdate.shortNotes(notes))
        assertEquals("• Selbst-Updater über GitHub", AppUpdate.shortNotes(notes, maxLines = 1))
        assertEquals("", AppUpdate.shortNotes(""))
    }

    @Test
    fun `sucht von selbst hoechstens einmal am Tag`() {
        val day = AppUpdate.CHECK_INTERVAL_MS
        assertTrue(AppUpdate.shouldCheck(nowMs = 1_000, lastCheckMs = 0))
        assertFalse(AppUpdate.shouldCheck(nowMs = day, lastCheckMs = 1))
        assertTrue(AppUpdate.shouldCheck(nowMs = day + 1, lastCheckMs = 1))
        // Uhr zurückgestellt: lieber einmal zu viel suchen.
        assertTrue(AppUpdate.shouldCheck(nowMs = 5, lastCheckMs = 10))
    }
}
