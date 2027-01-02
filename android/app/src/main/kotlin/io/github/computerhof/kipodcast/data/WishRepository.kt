package io.github.computerhof.kipodcast.data

import io.github.computerhof.kipodcast.core.AccessKey
import io.github.computerhof.kipodcast.core.AccessProblem
import io.github.computerhof.kipodcast.core.KeyRejection
import io.github.computerhof.kipodcast.core.MailboxException
import io.github.computerhof.kipodcast.core.MailboxProblem
import io.github.computerhof.kipodcast.core.TopicWish
import io.github.computerhof.kipodcast.core.WishBook
import io.github.computerhof.kipodcast.core.WishMailbox
import io.github.computerhof.kipodcast.core.WishSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Ausgang von „Testen und speichern“. Nie mit dem Schlüssel selbst. */
sealed interface KeyResult {
    data object Saved : KeyResult

    /** Die Eingabe ist kein brauchbarer Schlüssel; es wurde nichts gesendet. */
    data class Rejected(val reason: KeyRejection) : KeyResult

    /** GitHub hat ihn nicht angenommen oder war nicht erreichbar. */
    data class Failed(val problem: MailboxProblem) : KeyResult

    /** Der Keystore des Geräts hat ihn nicht verschlüsselt; gespeichert ist nichts. */
    data object NotStored : KeyResult
}

/**
 * Themenwünsche: merkt sie sofort auf dem Gerät und gleicht sie mit dem Briefkasten ab, sobald es geht. Den
 * Abgleich stößt [schedule] an; `true` heißt: Der Nutzer hat gerade etwas getan, also nicht auf einen wartenden
 * Lauf Rücksicht nehmen.
 */
class WishRepository(
    private val mailbox: WishMailbox,
    private val keys: AccessKeyStore,
    private val store: FileWishStore,
    private val schedule: (userRequest: Boolean) -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    val book: StateFlow<WishBook> = store.books
    val key: StateFlow<KeyStatus> = keys.status

    private val sync = WishSync(mailbox, store, now)

    /** Ein Abgleich nach dem anderen; auch der Schlüssel wechselt nie mitten in einem Lauf. */
    private val mutex = Mutex()

    fun wish(wish: TopicWish) = change { it.wish(wish) }

    fun withdraw(wish: TopicWish) = change { it.withdraw(wish) }

    fun retry(wish: TopicWish) = change { it.retry(wish) }

    private fun change(change: (WishBook) -> WishBook) {
        store.update(change)
        schedule(true)
    }

    /** Beim Öffnen der App: Offenes nachholen und nachsehen, was aus den Wünschen wurde. */
    fun refresh() {
        if (key.value.present && book.value.shouldSync(now())) schedule(false)
    }

    /** @param lastAttempt Scheitert auch dieser Versuch, zeigen die offenen Wünsche einen Fehler. */
    suspend fun sync(lastAttempt: Boolean): WishSync.Outcome = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (!keys.status.value.present) return@withContext WishSync.Outcome.DONE
            // Ein untauglicher Schlüssel wird nicht wieder und wieder probiert.
            if (store.book.access != null) return@withContext WishSync.Outcome.ACCESS
            val key = keys.load()
            if (key == null) {
                store.update { it.copy(access = AccessProblem.UNREADABLE) }
                return@withContext WishSync.Outcome.ACCESS
            }
            sync.run(key).also { if (it == WishSync.Outcome.RETRY && lastAttempt) sync.giveUp() }
        }
    }

    /** Prüft die Eingabe bei GitHub und speichert sie nur, wenn sie lesen und schreiben darf. */
    suspend fun testAndSave(input: String): KeyResult {
        val key = when (val check = AccessKey.check(input)) {
            is AccessKey.Check.Rejected -> return KeyResult.Rejected(check.reason)
            is AccessKey.Check.Valid -> check.key
        }
        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val expires = mailbox.check(key)
                    if (!keys.save(key, expires)) return@withContext KeyResult.NotStored
                    // Mit dem neuen Schlüssel bekommt alles Liegengebliebene noch einen Versuch.
                    store.update { book ->
                        book.entries.fold(book.copy(access = null)) { next, entry -> next.retry(entry.wish) }
                    }
                    schedule(true)
                    KeyResult.Saved
                } catch (e: MailboxException) {
                    KeyResult.Failed(e.problem)
                }
            }
        }
    }

    /** Entfernt Schlüssel und Wunschliste vom Gerät; gesendete Wünsche bleiben im Briefkasten. */
    suspend fun removeKey() = mutex.withLock {
        withContext(Dispatchers.IO) {
            keys.clear()
            store.update { WishBook() }
            Unit
        }
    }
}
