package io.github.computerhof.kipodcast.core

/**
 * Bringt den Briefkasten auf den Stand, den der Nutzer will. Jeder Lauf liest zuerst, was schon dort liegt, und
 * sendet nur, was fehlt: So entsteht auch dann kein Wunsch doppelt, wenn die Antwort auf ein früheres Senden
 * verloren ging, die App dabei beendet wurde oder ein zweites Gerät denselben Wunsch geschickt hat.
 *
 * Läufe dürfen sich nicht überschneiden; dafür sorgt der Aufrufer.
 */
class WishSync(
    private val mailbox: WishMailbox,
    private val store: WishStore,
    private val now: () -> Long = System::currentTimeMillis,
) {
    enum class Outcome {
        /** Fertig; Gescheitertes ist im Buch vermerkt. */
        DONE,

        /** Später noch einmal versuchen. */
        RETRY,

        /** Der Schlüssel taugt nicht; weitere Versuche wären zwecklos. */
        ACCESS,
    }

    fun run(key: AccessKey): Outcome = try {
        val remote = mailbox.list(key).groupBy { it.wish }
        store.update { book -> book.merge(remote.mapValues { (_, found) -> found.furthest() }, now()) }
        for (entry in store.book.entries.filter { it.pending }) {
            val found = remote[entry.wish].orEmpty()
            try {
                if (entry.want) send(key, entry.wish, found) else withdraw(key, entry.wish, found)
            } catch (e: MailboxException) {
                // Eine unerwartete Antwort betrifft nur diesen Wunsch, alles andere auch die übrigen.
                if (e.problem != MailboxProblem.UNEXPECTED) throw e
                store.update { it.fail(entry.wish) }
            }
        }
        Outcome.DONE
    } catch (e: MailboxException) {
        when (e.problem) {
            MailboxProblem.TEMPORARY -> Outcome.RETRY
            MailboxProblem.UNAUTHORIZED -> blocked(AccessProblem.UNAUTHORIZED)
            MailboxProblem.FORBIDDEN -> blocked(AccessProblem.FORBIDDEN)
            MailboxProblem.UNEXPECTED -> {
                giveUp()
                Outcome.DONE
            }
        }
    }

    /** Genug vergebliche Versuche: Offenes zeigt jetzt einen Fehler und wartet auf „wiederholen“. */
    fun giveUp() {
        store.update { it.failAll() }
    }

    private fun blocked(problem: AccessProblem): Outcome {
        store.update { it.copy(access = problem) }
        return Outcome.ACCESS
    }

    private fun send(key: AccessKey, wish: TopicWish, found: List<MailboxWish>) {
        if (found.isNotEmpty()) {
            store.update { it.settle(wish, want = true, found.furthest()) }
            return
        }
        // In der Zwischenzeit zurückgenommen? Dann gar nicht erst senden.
        val entry = store.update { it.attempt(wish) }.entry(wish)
        if (entry == null || !entry.want) return
        val sent = mailbox.send(key, wish)
        store.update { it.settle(wish, want = true, sent.progress) }
    }

    private fun withdraw(key: AccessKey, wish: TopicWish, found: List<MailboxWish>) {
        // Zu spät, wenn der Nachtlauf ihn schon hat: Dann gilt wieder der Stand des Briefkastens.
        if (found.isNotEmpty() && found.furthest().removable) {
            val owner = mailbox.ownerId(key)
            val (own, foreign) = found.partition { it.authorId == owner }
            for (comment in own) mailbox.delete(key, comment.id)
            store.update { it.settle(wish, want = false, foreign.takeIf { rest -> rest.isNotEmpty() }?.furthest()) }
        } else {
            store.update { it.settle(wish, want = false, found.takeIf { rest -> rest.isNotEmpty() }?.furthest()) }
        }
    }

    /** Liegt derselbe Wunsch mehrfach vor, zählt der am weitesten gediehene. */
    private fun List<MailboxWish>.furthest(): WishProgress = maxOf { it.progress }
}
