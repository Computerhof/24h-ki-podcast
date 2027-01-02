package io.github.computerhof.kipodcast.data

import io.github.computerhof.kipodcast.core.AccessKey
import io.github.computerhof.kipodcast.core.AccessProblem
import io.github.computerhof.kipodcast.core.KeyRejection
import io.github.computerhof.kipodcast.core.MailboxException
import io.github.computerhof.kipodcast.core.MailboxProblem
import io.github.computerhof.kipodcast.core.MailboxWish
import io.github.computerhof.kipodcast.core.TopicWish
import io.github.computerhof.kipodcast.core.WishBook
import io.github.computerhof.kipodcast.core.WishMailbox
import io.github.computerhof.kipodcast.core.WishProgress
import io.github.computerhof.kipodcast.core.WishState
import io.github.computerhof.kipodcast.core.WishSync
import java.io.File
import java.nio.file.Files
import java.security.GeneralSecurityException
import java.time.LocalDate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Speicherung von Schlüssel und Wünschen auf dem Gerät und das Zusammenspiel mit dem Abgleich. */
class WishRepositoryTest {
    private val directory: File = Files.createTempDirectory("kipodcast-wishes").toFile()
    private val keyText = "github_pat_" + "TESTSCHLUESSEL".repeat(3)
    private val wish = TopicWish("2027-01-01", 3)

    @After
    fun cleanUp() {
        directory.deleteRecursively()
    }

    /** Wie der Keystore, nur mit einem Schlüssel im Speicher. */
    private class MemoryBox : SecretBox {
        private var key: SecretKey? = KeyGenerator.getInstance("AES").generateKey()
        override fun seal(plain: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key ?: throw GeneralSecurityException())
            return cipher.iv + cipher.doFinal(plain)
        }

        override fun open(sealed: ByteArray): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key ?: throw GeneralSecurityException(), GCMParameterSpec(128, sealed, 0, 12))
            return cipher.doFinal(sealed, 12, sealed.size - 12)
        }

        override fun forget() {
            key = null
        }
    }

    private class FakeMailbox : WishMailbox {
        val wishes = mutableListOf<MailboxWish>()
        var calls = 0
        var failure: MailboxProblem? = null

        private fun <T> call(answer: () -> T): T {
            calls++
            failure?.let { throw MailboxException(it) }
            return answer()
        }

        override fun check(key: AccessKey) = call<LocalDate?> { LocalDate.of(2027, 12, 31) }
        override fun list(key: AccessKey) = call { wishes.toList() }
        override fun send(key: AccessKey, wish: TopicWish) =
            call { MailboxWish(calls.toLong(), 7, wish, WishProgress.OPEN).also { wishes += it } }
        override fun ownerId(key: AccessKey) = call { 7L }
        override fun delete(key: AccessKey, id: Long) {
            call { wishes.removeIf { it.id == id } }
        }
    }

    private val mailbox = FakeMailbox()
    private val box = MemoryBox()
    private val keyFile = File(directory, "wishes/key")
    private val bookFile = File(directory, "wishes/book.json")
    private val scheduled = mutableListOf<Boolean>()

    private fun repository(box: SecretBox = this.box) =
        WishRepository(mailbox, EncryptedAccessKeyStore(keyFile, box), FileWishStore(bookFile), { scheduled += it })

    @Test
    fun `der Schlüssel liegt nur verschlüsselt auf dem Gerät und übersteht den Neustart`() = runBlocking<Unit> {
        assertEquals(KeyResult.Saved, repository().testAndSave(" $keyText\n"))
        for (file in directory.walk().filter { it.isFile }) {
            val text = file.readText(Charsets.ISO_8859_1)
            assertFalse(file.name, keyText in text || "github_pat" in text || "TESTSCHLUESSEL" in text)
            val decoded = text.lines().mapNotNull { runCatching { java.util.Base64.getDecoder().decode(it) }.getOrNull() }
            assertTrue(file.name, decoded.none { "github_pat" in it.toString(Charsets.ISO_8859_1) })
        }
        val restarted = EncryptedAccessKeyStore(keyFile, box)
        assertEquals(KeyStatus(present = true, expires = LocalDate.of(2027, 12, 31)), restarted.status.value)
        assertEquals(keyText, restarted.load()?.reveal())
        assertNull("Auf einem anderen Gerät ist die Datei wertlos", EncryptedAccessKeyStore(keyFile, MemoryBox()).load())
    }

    @Test
    fun `gespeichert wird nur, was GitHub annimmt`() = runBlocking<Unit> {
        val repository = repository()
        assertEquals(KeyResult.Rejected(KeyRejection.CLASSIC), repository.testAndSave("ghp_" + "A".repeat(36)))
        assertEquals("Ein klassischer Schlüssel verlässt das Gerät nicht", 0, mailbox.calls)
        for (problem in MailboxProblem.entries) {
            mailbox.failure = problem
            val result = repository.testAndSave(keyText)
            assertEquals(KeyResult.Failed(problem), result)
            assertFalse(keyText in result.toString())
        }
        assertFalse(repository.key.value.present)
        assertFalse(keyFile.exists())
    }

    @Test
    fun `offline gemerkt, nach dem Neustart gesendet`() = runBlocking<Unit> {
        val first = repository()
        first.testAndSave(keyText)
        mailbox.failure = MailboxProblem.TEMPORARY
        scheduled.clear()
        first.wish(wish)
        assertEquals("Der Auftrag ist erteilt", listOf(true), scheduled)
        assertEquals(WishSync.Outcome.RETRY, first.sync(lastAttempt = false))

        mailbox.failure = null
        val second = repository()
        assertEquals(WishState.SENDING, second.book.value.state(wish))
        second.refresh()
        assertEquals("Beim Öffnen wird Offenes nachgeholt", listOf(true, false), scheduled)
        second.sync(lastAttempt = false)
        second.sync(lastAttempt = false)
        assertEquals(listOf(wish), mailbox.wishes.map { it.wish })
        assertEquals(WishState.WISHED, second.book.value.state(wish))
    }

    @Test
    fun `der letzte vergebliche Versuch zeigt den Fehler`() = runBlocking<Unit> {
        val repository = repository()
        repository.testAndSave(keyText)
        repository.wish(wish)
        mailbox.failure = MailboxProblem.TEMPORARY
        repository.sync(lastAttempt = false)
        assertEquals(WishState.SENDING, repository.book.value.state(wish))
        repository.sync(lastAttempt = true)
        assertEquals(WishState.FAILED, repository.book.value.state(wish))
    }

    @Test
    fun `ein abgelaufener Schlüssel wird nur einmal probiert, ein neuer holt alles nach`() = runBlocking<Unit> {
        val repository = repository()
        repository.testAndSave(keyText)
        repository.wish(wish)
        mailbox.failure = MailboxProblem.UNAUTHORIZED
        repository.sync(lastAttempt = false)
        mailbox.calls = 0
        scheduled.clear()
        repeat(5) {
            repository.refresh()
            assertEquals(WishSync.Outcome.ACCESS, repository.sync(lastAttempt = false))
        }
        assertEquals("Keine weiteren Anfragen", 0, mailbox.calls)
        assertTrue(scheduled.isEmpty())

        mailbox.failure = null
        assertEquals(KeyResult.Saved, repository.testAndSave(keyText))
        assertEquals(listOf(true), scheduled)
        repository.sync(lastAttempt = false)
        assertEquals(WishState.WISHED, repository.book.value.state(wish))
    }

    @Test
    fun `ein unlesbarer Schlüssel wird gemeldet`() = runBlocking<Unit> {
        repository().testAndSave(keyText)
        val moved = repository(MemoryBox())
        assertEquals(WishSync.Outcome.ACCESS, moved.sync(lastAttempt = false))
        assertEquals(AccessProblem.UNREADABLE, moved.book.value.access)
    }

    @Test
    fun `Entfernen löscht Schlüssel und Wunschliste vom Gerät`() = runBlocking<Unit> {
        val repository = repository()
        repository.testAndSave(keyText)
        repository.wish(wish)
        repository.removeKey()
        assertFalse(keyFile.exists())
        assertEquals(KeyStatus(present = false), repository.key.value)
        assertEquals(WishBook(), repository.book.value)
        mailbox.calls = 0
        repository.sync(lastAttempt = false)
        repository.refresh()
        assertEquals(0, mailbox.calls)
    }

    @Test
    fun `von Sicherung und Geräteübertragung ausgenommen`() {
        val rules = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/xml/data_extraction_rules.xml")).documentElement
        for (section in listOf("cloud-backup", "device-transfer")) {
            val excludes = (rules.getElementsByTagName(section).item(0) as Element).getElementsByTagName("exclude")
            val paths = (0 until excludes.length).map { excludes.item(it) as Element }
                .map { it.getAttribute("domain") to it.getAttribute("path") }
            assertTrue(section, ("root" to "no_backup") in paths)
        }
        assertTrue("noBackupFilesDir" in File("src/main/kotlin/io/github/computerhof/kipodcast/PodcastApp.kt").readText())
    }

    @Test
    fun `die veröffentlichte App kennt nur GitHub als Gegenstelle`() {
        val source = File("src/release/kotlin/io/github/computerhof/kipodcast/data/WishEndpoint.kt").readText()
        assertTrue("fun wishEndpoint(context: Context): String = GitHubWishMailbox.API" in source)
        assertFalse(File("src/release/res").exists() || File("src/release/AndroidManifest.xml").exists())
        assertFalse("networkSecurityConfig" in File("src/main/AndroidManifest.xml").readText())
    }

    /** Wer mit dem Schlüssel umgeht, schreibt nichts ins Protokoll und nichts in die Zwischenablage. */
    @Test
    fun `im Umgang mit dem Schlüssel gibt es weder Protokoll noch Zwischenablage`() {
        val files = (File("src/main").walk() + File("../core/src/main").walk())
            .filter { it.extension == "kt" && ("Wish" in it.name || "AccessKey" in it.name || "SecretBox" in it.name) }
            .toList()
        assertTrue("Dateien gefunden: ${files.size}", files.size >= 9)
        val forbidden = Regex("""\bLog\.|println|printStackTrace|[Cc]lipboard""")
        for (file in files) assertNull(file.name, forbidden.find(file.readText())?.value)
    }
}
