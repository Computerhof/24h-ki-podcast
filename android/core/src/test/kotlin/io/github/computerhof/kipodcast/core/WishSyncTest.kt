package io.github.computerhof.kipodcast.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Zustände eines Wunsches, Abgleich und die Frage, ob etwas doppelt gesendet wird. */
class WishSyncTest {
    private val github = FakeGitHub()
    private val store = MemoryWishStore()
    private var time = 1_000_000_000L
    private val sync = WishSync(github.mailbox, store) { time }
    private val wish = TopicWish("2027-01-01", 3)
    private val other = TopicWish("2027-01-01", 5)

    @After
    fun close() = github.close()

    private val state get() = store.book.state(wish)
    private fun run() = sync.run(TEST_KEY)
    private fun want(target: TopicWish = wish) = store.update { it.wish(target) }
    private fun withdraw() = store.update { it.withdraw(wish) }

    @Test
    fun `vom Knopf bis zur erschienenen Vertiefung`() {
        assertEquals(WishState.NONE, state)
        want()
        assertEquals(WishState.SENDING, state)
        assertEquals(WishSync.Outcome.DONE, run())
        assertEquals(WishState.WISHED, state)
        github.react("eyes")
        run()
        assertEquals(WishState.PLANNED, state)
        github.react("rocket")
        run()
        assertEquals(WishState.DONE, state)
        assertEquals("Gesendet wird nur einmal", 1, github.sent("POST").size)
    }

    @Test
    fun `was schon im Briefkasten liegt, wird nicht noch einmal gesendet`() {
        github.add(wish.encode())
        want()
        run()
        assertEquals(WishState.WISHED, state)
        assertTrue(github.sent("POST").isEmpty())
    }

    @Test
    fun `reißt die Verbindung nach dem Senden ab, entsteht kein zweiter Wunsch`() {
        want()
        github.dropNextPostReply = true
        assertEquals(WishSync.Outcome.RETRY, run())
        assertEquals("Ob er ankam, ist noch offen", WishState.SENDING, state)
        assertEquals(WishSync.Outcome.DONE, run())
        assertEquals(WishState.WISHED, state)
        assertEquals(1, github.comments.size)
    }

    @Test
    fun `nach einem Abriss zurückgenommen, wird der angekommene Wunsch gelöscht`() {
        want()
        github.dropNextPostReply = true
        run()
        withdraw()
        assertEquals("Könnte angekommen sein, also nicht einfach vergessen", WishState.WITHDRAWING, state)
        run()
        assertEquals(WishState.NONE, state)
        assertTrue(github.comments.isEmpty())
    }

    @Test
    fun `wiederholte Tipps und Läufe senden nur einmal`() {
        repeat(3) { want() }
        repeat(3) { run() }
        want()
        run()
        assertEquals(1, github.comments.size)
    }

    @Test
    fun `offline gemerkt und später gesendet`() {
        val offline = WishSync(FakeGitHub().also { it.close() }.mailbox, store) { time }
        want()
        want(other)
        assertEquals(WishSync.Outcome.RETRY, offline.run(TEST_KEY))
        assertEquals(WishState.SENDING, state)
        store.book = WishBook.decode(store.book.encode()) // Neustart der App
        run()
        assertEquals(listOf(wish.encode(), other.encode()), github.comments.map { it.body })
    }

    @Test
    fun `nie Gesendetes verschwindet beim Zurücknehmen ohne Netz`() {
        want()
        withdraw()
        assertEquals(WishState.NONE, state)
        assertTrue(store.book.entries.isEmpty())
    }

    @Test
    fun `Zurücknehmen löscht nur den eigenen Kommentar zu diesem Wunsch`() {
        val foreign = github.add(wish.encode(), user = 99)
        val note = github.add("Notiz")
        github.add(other.encode())
        github.add(wish.encode())
        run()
        withdraw()
        assertEquals(WishState.WITHDRAWING, state)
        run()
        assertEquals(listOf(foreign.body, note.body, other.encode()), github.comments.map { it.body })
        assertEquals(1, github.sent("DELETE").size)
    }

    @Test
    fun `eingeplant oder erledigt wird nichts mehr gelöscht`() {
        for (reaction in listOf("eyes", "rocket")) {
            github.comments.clear()
            store.book = WishBook()
            want()
            run()
            withdraw()
            github.react(reaction) // Der Nachtlauf war schneller.
            run()
            assertEquals(if (reaction == "eyes") WishState.PLANNED else WishState.DONE, state)
            assertEquals(1, github.comments.size)
            withdraw()
            run()
            assertEquals(1, github.comments.size)
        }
        assertTrue(github.sent("DELETE").isEmpty())
    }

    @Test
    fun `ein abgewiesener Wunsch lässt sich entfernen und wird nicht von selbst wiederholt`() {
        want()
        run()
        github.react("confused")
        run()
        assertEquals(WishState.REJECTED, state)
        assertEquals(1, github.sent("POST").size)
        withdraw()
        run()
        assertEquals(WishState.NONE, state)
        assertTrue(github.comments.isEmpty())
    }

    @Test
    fun `während des Sendens zurückgenommen, wird danach gelöscht`() {
        want()
        github.intercept = { if (it.method == "POST") withdraw().let { null } else null }
        run()
        assertEquals(WishState.WITHDRAWING, state)
        github.intercept = { null }
        run()
        assertEquals(WishState.NONE, state)
        assertTrue(github.comments.isEmpty())
    }

    @Test
    fun `401 und 403 halten an, bis ein neuer Schlüssel da ist`() {
        for ((code, problem) in listOf(401 to AccessProblem.UNAUTHORIZED, 403 to AccessProblem.FORBIDDEN)) {
            store.book = WishBook().wish(wish).wish(other)
            github.requests.clear()
            github.intercept = { FakeGitHub.Reply(code, "{}") }
            assertEquals(WishSync.Outcome.ACCESS, run())
            assertEquals("Ein Versuch, keine Schleife", 1, github.requests.size)
            assertEquals(problem, store.book.access)
            assertEquals(WishState.FAILED, state)
            assertEquals(WishTap.SETUP, store.book.tap(wish, hasKey = true))
            assertFalse("Auch später nicht von selbst", store.book.shouldSync(Long.MAX_VALUE))
        }
    }

    @Test
    fun `403 erst beim Senden`() {
        want()
        want(other)
        github.intercept = { if (it.method == "POST") FakeGitHub.Reply(403, "{}") else null }
        assertEquals(WishSync.Outcome.ACCESS, run())
        assertEquals(1, github.sent("POST").size)
        assertEquals(WishState.FAILED, state)
    }

    @Test
    fun `nach vergeblichen Versuchen Fehler mit Wiederholen`() {
        want()
        github.intercept = { FakeGitHub.Reply(503) }
        assertEquals(WishSync.Outcome.RETRY, run())
        assertEquals(WishState.SENDING, state)
        sync.giveUp()
        assertEquals(WishState.FAILED, state)
        assertEquals(WishTap.RETRY, store.book.tap(wish, hasKey = true))
        github.intercept = { null }
        run()
        assertTrue("Erst auf Wunsch wieder", github.comments.isEmpty())
        store.update { it.retry(wish) }
        run()
        assertEquals(WishState.WISHED, state)
    }

    @Test
    fun `eine unerwartete Antwort trifft nur diesen Wunsch`() {
        want()
        want(other)
        github.intercept = { if (it.method == "POST" && "\\\"kapitel\\\":3" in it.body) FakeGitHub.Reply(422, "{}") else null }
        assertEquals(WishSync.Outcome.DONE, run())
        assertEquals(WishState.FAILED, state)
        assertEquals(WishState.WISHED, store.book.state(other))
    }

    @Test
    fun `im Briefkasten Gelöschtes ist nicht mehr gewünscht, Fremdes wird angezeigt`() {
        want()
        run()
        github.comments.clear()
        github.add(other.encode(), FakeGitHub.OWNER, "eyes")
        run()
        assertEquals(WishState.NONE, state)
        assertEquals(WishState.PLANNED, store.book.state(other))
    }

    @Test
    fun `was ein Tipp tut`() {
        fun tap(book: WishBook, hasKey: Boolean = true) = book.tap(wish, hasKey)
        val open = WishBook(listOf(WishEntry(wish.folge, wish.kapitel, dirty = false, progress = WishProgress.OPEN)))
        fun with(progress: WishProgress) = WishBook(listOf(open.entries.single().copy(progress = progress)))
        assertEquals(WishTap.SETUP, tap(WishBook(), hasKey = false))
        assertEquals(WishTap.WISH, tap(WishBook()))
        assertEquals(WishTap.WITHDRAW, tap(WishBook().wish(wish)))
        assertEquals(WishTap.WITHDRAW, tap(open))
        assertEquals(WishTap.WISH, tap(open.withdraw(wish)))
        assertEquals(WishTap.WITHDRAW, tap(with(WishProgress.REJECTED)))
        assertEquals(WishTap.NOTHING, tap(with(WishProgress.PLANNED)))
        assertEquals(WishTap.NOTHING, tap(with(WishProgress.DONE)))
    }

    @Test
    fun `beim Öffnen wird nur nachgesehen, wenn es nötig ist`() {
        run()
        assertFalse(store.book.shouldSync(time + 60_000))
        assertTrue(store.book.shouldSync(time + WishBook.CHECK_INTERVAL_MS))
        want()
        assertTrue(store.book.shouldSync(time + 60_000))
    }

    @Test
    fun `ein unlesbares Buch beginnt leer`() {
        for (text in listOf("", "kaputt", "[]", """{"entries":[{"folge":"gestern","kapitel":1}]}""")) {
            assertEquals(WishBook(), WishBook.decode(text))
        }
    }
}
