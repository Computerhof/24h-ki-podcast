package io.github.computerhof.kipodcast.core

import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Was über die Leitung geht – gegen einen nachgebauten Server. */
class GitHubWishMailboxTest {
    private val github = FakeGitHub()
    private val wish = TopicWish("2027-01-01", 3)

    @After
    fun close() = github.close()

    private fun problem(action: () -> Unit): MailboxProblem = assertThrows(MailboxException::class.java) { action() }.problem

    private fun list() = github.mailbox.list(TEST_KEY)

    @Test
    fun `ein Wunsch ist genau ein Kommentar am Eintrag Nr 1`() {
        val sent = github.mailbox.send(TEST_KEY, wish)
        assertEquals(WishProgress.OPEN, sent.progress)
        val request = github.requests.single()
        assertEquals("POST", request.method)
        assertEquals("/repos/Computerhof/podcast-wuensche/issues/1/comments", request.path)
        assertEquals("""{"body":"{\"v\":1,\"folge\":\"2027-01-01\",\"kapitel\":3}"}""", request.body)
        assertEquals("""{"v":1,"folge":"2027-01-01","kapitel":3}""", github.comments.single().body)
    }

    @Test
    fun `Reaktionen sind die Rückmeldung`() {
        for (kapitel in 1..6) {
            val reactions = when (kapitel) {
                1 -> arrayOf()
                2 -> arrayOf("eyes")
                3 -> arrayOf("eyes", "rocket")
                4 -> arrayOf("confused")
                5 -> arrayOf("+1")
                else -> arrayOf("confused", "eyes")
            }
            github.add(TopicWish("2027-01-01", kapitel).encode(), FakeGitHub.OWNER, *reactions)
        }
        github.add("Kein Wunsch")
        assertEquals(
            listOf(
                WishProgress.OPEN, WishProgress.PLANNED, WishProgress.DONE,
                WishProgress.REJECTED, WishProgress.OPEN, WishProgress.PLANNED,
            ),
            list().map { it.progress },
        )
    }

    @Test
    fun `auch lange Listen werden vollständig gelesen`() {
        repeat(250) { github.add(TopicWish("2027-01-01", it + 1).encode()) }
        assertEquals((1..250).toList(), list().map { it.wish.kapitel })
    }

    @Test
    fun `ohne Angabe der Reaktionen gilt kein Wunsch als offen`() {
        github.intercept = { FakeGitHub.Reply(200, """[{"id":1,"user":{"id":7},"body":"{\"v\":1,\"folge\":\"2027-01-01\",\"kapitel\":3}"}]""") }
        assertEquals(MailboxProblem.UNEXPECTED, problem { list() })
    }

    @Test
    fun `der Test des Schlüssels prüft Lesen und Schreiben und hinterlässt nichts`() {
        assertEquals(LocalDate.of(2027, 12, 31), github.mailbox.check(TEST_KEY))
        assertTrue(github.comments.isEmpty())
        github.expiry = null
        assertNull(github.mailbox.check(TEST_KEY))
    }

    @Test
    fun `ein Schlüssel nur zum Lesen fällt schon beim Test auf`() {
        github.intercept = { if (it.method == "POST") FakeGitHub.Reply(403, "{}") else null }
        assertEquals(MailboxProblem.FORBIDDEN, problem { github.mailbox.check(TEST_KEY) })
    }

    @Test
    fun `Status und ihre Bedeutung`() {
        fun status(code: Int, vararg headers: Pair<String, String>, body: String = "{}"): MailboxProblem {
            github.intercept = { FakeGitHub.Reply(code, body, mapOf(*headers)) }
            val read = problem { list() }
            assertEquals("Lesen und Schreiben werten $code gleich", read, problem { github.mailbox.send(TEST_KEY, wish) })
            return read
        }
        assertEquals(MailboxProblem.UNAUTHORIZED, status(401))
        assertEquals(MailboxProblem.FORBIDDEN, status(403))
        assertEquals("Repository für den Schlüssel unsichtbar", MailboxProblem.FORBIDDEN, status(404))
        assertEquals(MailboxProblem.TEMPORARY, status(403, "x-ratelimit-remaining" to "0"))
        assertEquals(MailboxProblem.TEMPORARY, status(403, "Retry-After" to "60"))
        assertEquals(MailboxProblem.TEMPORARY, status(403, body = """{"message":"You have exceeded a secondary rate limit"}"""))
        assertEquals(MailboxProblem.TEMPORARY, status(429))
        assertEquals(MailboxProblem.TEMPORARY, status(500))
        assertEquals(MailboxProblem.TEMPORARY, status(503))
        assertEquals(MailboxProblem.UNEXPECTED, status(422))
        assertEquals(MailboxProblem.UNEXPECTED, status(200, body = "<html>Anmeldung im Hotel-WLAN</html>"))
    }

    @Test
    fun `ohne Verbindung ist es ein vorübergehender Fehler`() {
        github.close()
        assertEquals(MailboxProblem.TEMPORARY, problem { list() })
    }

    @Test
    fun `einer Weiterleitung folgt der Schlüssel nicht`() {
        FakeGitHub().use { stranger ->
            for (code in listOf(301, 302, 303, 307, 308)) {
                github.intercept = { FakeGitHub.Reply(code, headers = mapOf("Location" to stranger.endpoint + it.path)) }
                assertEquals("$code", MailboxProblem.UNEXPECTED, problem { list() })
                assertEquals("$code", MailboxProblem.UNEXPECTED, problem { github.mailbox.send(TEST_KEY, wish) })
            }
            assertTrue("Der fremde Server darf nichts bekommen", stranger.requests.isEmpty())
        }
    }

    @Test
    fun `eine andere Adresse als GitHub lässt sich nicht einstellen`() {
        for (endpoint in listOf(
            "http://api.github.com", "https://api.github.com.example.org", "https://example.org", "https://api.github.com/",
            "http://127.0.0.1.example.org:80", "http://127.0.0.1:80@example.org", "http://192.168.0.1:80",
        )) {
            assertThrows(endpoint, IllegalArgumentException::class.java) { GitHubWishMailbox("Test", endpoint) }
        }
        assertEquals("https://api.github.com", GitHubWishMailbox.API)
        GitHubWishMailbox("Test")
    }

    @Test
    fun `schon Gelöschtes zu löschen ist kein Fehler`() {
        github.mailbox.delete(TEST_KEY, 4711)
        assertEquals("/repos/Computerhof/podcast-wuensche/issues/comments/4711", github.requests.single().path)
    }

    @Test
    fun `der Schlüssel steht in keiner Meldung und keiner Ausgabe`() {
        val captured = ByteArrayOutputStream()
        val (out, err) = System.out to System.err
        val messages = StringBuilder()
        try {
            PrintStream(captured, true).let {
                System.setOut(it)
                System.setErr(it)
            }
            val store = MemoryWishStore(WishBook().wish(wish))
            val sync = WishSync(github.mailbox, store)
            // Auch wenn die Gegenstelle den Schlüssel in ihrer Antwort wiederholt.
            val echo = """{"message":"Bearer $TEST_KEY_TEXT","documentation_url":"$TEST_KEY_TEXT"}"""
            for (code in listOf(200, 302, 400, 401, 403, 404, 422, 500)) {
                github.intercept = { FakeGitHub.Reply(code, echo) }
                for (action in listOf<() -> Any?>(
                    { github.mailbox.check(TEST_KEY) }, { list() }, { github.mailbox.send(TEST_KEY, wish) },
                    { github.mailbox.ownerId(TEST_KEY) }, { github.mailbox.delete(TEST_KEY, 1) },
                )) {
                    runCatching(action).exceptionOrNull()?.let { messages.append(it.stackTraceToString()) }
                }
                sync.run(TEST_KEY)
                messages.append(store.book).append(store.book.encode())
            }
            github.close()
            messages.append(runCatching { list() }.exceptionOrNull()!!.stackTraceToString())
        } finally {
            System.setOut(out)
            System.setErr(err)
        }
        assertTrue("Der Test hat wirklich Meldungen gesammelt", "MailboxException" in messages)
        assertFalse("In einer Meldung", TEST_KEY_TEXT in messages)
        assertFalse("In der Ausgabe", TEST_KEY_TEXT in captured.toString())
        assertTrue("Nur im Kopf der Anfrage", github.requests.none { TEST_KEY_TEXT in it.path || TEST_KEY_TEXT in it.body })
    }
}
