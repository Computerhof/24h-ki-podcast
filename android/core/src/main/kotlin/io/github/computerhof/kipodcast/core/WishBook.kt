package io.github.computerhof.kipodcast.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Was „Mehr dazu“ an einem Kapitel zeigt. */
enum class WishState { NONE, SENDING, WITHDRAWING, WISHED, PLANNED, DONE, REJECTED, FAILED }

/** Was ein Tipp auf „Mehr dazu“ auslöst. */
enum class WishTap { SETUP, WISH, WITHDRAW, RETRY, NOTHING }

/** Warum der gespeicherte Schlüssel nicht mehr taugt; bis er ersetzt ist, fragt die App nicht mehr an. */
@Serializable
enum class AccessProblem { UNAUTHORIZED, FORBIDDEN, UNREADABLE }

/**
 * Was die App über einen Wunsch weiß. [want] ist der Wille des Nutzers, [progress] der letzte bekannte Stand im
 * Briefkasten (`null` = liegt dort nicht). [dirty] heißt: Beides ist noch abzugleichen.
 */
@Serializable
data class WishEntry(
    val folge: String,
    val kapitel: Int,
    val want: Boolean = true,
    val dirty: Boolean = true,
    /** Das Senden wurde begonnen; ob es ankam, weiß nur der Briefkasten. */
    val attempted: Boolean = false,
    val progress: WishProgress? = null,
    /** Der Abgleich ist gescheitert und wartet auf „wiederholen“. */
    val failed: Boolean = false,
) {
    val wish: TopicWish get() = TopicWish(folge, kapitel)
    val pending: Boolean get() = dirty && !failed
}

/** Alle Wünsche mit ihrem Stand. Unveränderlich; jede Änderung ergibt ein neues Buch. */
@Serializable
data class WishBook(
    val entries: List<WishEntry> = emptyList(),
    val access: AccessProblem? = null,
    /** Zeitpunkt des letzten gelungenen Abgleichs. */
    val checkedAtMs: Long = 0,
) {
    fun entry(wish: TopicWish): WishEntry? = entries.firstOrNull { it.folge == wish.folge && it.kapitel == wish.kapitel }

    fun state(wish: TopicWish): WishState {
        val entry = entry(wish) ?: return WishState.NONE
        if (entry.dirty) {
            return when {
                entry.failed || access != null -> WishState.FAILED
                entry.want -> WishState.SENDING
                else -> WishState.WITHDRAWING
            }
        }
        return when (entry.progress) {
            null -> WishState.NONE
            WishProgress.OPEN -> WishState.WISHED
            WishProgress.PLANNED -> WishState.PLANNED
            WishProgress.DONE -> WishState.DONE
            WishProgress.REJECTED -> WishState.REJECTED
        }
    }

    fun tap(wish: TopicWish, hasKey: Boolean): WishTap = when (state(wish)) {
        WishState.PLANNED, WishState.DONE -> WishTap.NOTHING
        // Mit einem untauglichen Schlüssel bliebe jeder weitere Auftrag liegen.
        else if !hasKey || access != null -> WishTap.SETUP
        WishState.NONE, WishState.WITHDRAWING -> WishTap.WISH
        WishState.FAILED -> WishTap.RETRY
        WishState.SENDING, WishState.WISHED, WishState.REJECTED -> WishTap.WITHDRAW
    }

    /** Der Nutzer wünscht sich das Kapitel. Ein schon vorhandener Wunsch bleibt, wie er ist. */
    fun wish(wish: TopicWish): WishBook {
        val entry = entry(wish) ?: return copy(entries = entries + WishEntry(wish.folge, wish.kapitel))
        return if (entry.want) this else change(wish) { it.copy(want = true, dirty = true, failed = false) }
    }

    /** Der Nutzer nimmt den Wunsch zurück. Was nie gesendet wurde, verschwindet sofort. */
    fun withdraw(wish: TopicWish): WishBook = change(wish) {
        when {
            it.progress?.removable == false -> it
            it.progress == null && !it.attempted -> null
            else -> it.copy(want = false, dirty = true, failed = false)
        }
    }

    fun retry(wish: TopicWish): WishBook = change(wish) { it.copy(failed = false) }

    /** Soll die App von sich aus abgleichen (beim Öffnen)? */
    fun shouldSync(nowMs: Long): Boolean = access == null &&
        (entries.any { it.pending } || nowMs < checkedAtMs || nowMs - checkedAtMs >= CHECK_INTERVAL_MS)

    // ---------- Abgleich (siehe WishSync) ----------

    /** Übernimmt den Stand des Briefkastens; Aufträge, die er noch nicht erfüllt, bleiben offen. */
    internal fun merge(remote: Map<TopicWish, WishProgress>, nowMs: Long): WishBook {
        val known = entries.mapNotNull { entry ->
            val progress = remote[entry.wish]
            when {
                // Gewünscht und schon da: gesendet, auch wenn die Antwort darauf nie ankam.
                progress != null && entry.want -> entry.copy(dirty = false, failed = false, progress = progress)
                progress == null && entry.want && entry.dirty -> entry.copy(progress = null)
                progress == null -> null
                else -> entry.copy(progress = progress)
            }
        }
        val added = (remote.keys - entries.map { it.wish }.toSet())
            .map { WishEntry(it.folge, it.kapitel, dirty = false, progress = remote[it]) }
        return copy(entries = known + added, access = null, checkedAtMs = nowMs)
    }

    /** Vermerkt direkt vor dem Senden, dass es begonnen hat. */
    internal fun attempt(wish: TopicWish): WishBook =
        change(wish) { if (it.want && it.dirty) it.copy(attempted = true) else it }

    /**
     * Der Auftrag [want] ist ausgeführt, im Briefkasten steht jetzt [progress]. Hat der Nutzer es sich inzwischen
     * anders überlegt, bleibt sein neuer Auftrag offen.
     */
    internal fun settle(wish: TopicWish, want: Boolean, progress: WishProgress?): WishBook = change(wish) {
        when {
            it.want != want && progress?.removable != false -> it.copy(progress = progress)
            progress == null -> null
            else -> it.copy(want = true, dirty = false, failed = false, progress = progress)
        }
    }

    internal fun fail(wish: TopicWish): WishBook = change(wish) { if (it.dirty) it.copy(failed = true) else it }

    internal fun failAll(): WishBook = copy(entries = entries.map { if (it.dirty) it.copy(failed = true) else it })

    private fun change(wish: TopicWish, change: (WishEntry) -> WishEntry?): WishBook =
        copy(entries = entries.mapNotNull { if (it.folge == wish.folge && it.kapitel == wish.kapitel) change(it) else it })

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        /** So oft sieht die App beim Öffnen höchstens nach, was aus den Wünschen wurde. */
        const val CHECK_INTERVAL_MS = 15 * 60 * 1000L

        private val json = Json { ignoreUnknownKeys = true }

        /** Liest ein gespeichertes Buch; Unlesbares ergibt ein leeres (der Stand kommt aus dem Briefkasten zurück). */
        fun decode(text: String): WishBook = try {
            val book = json.decodeFromString(serializer(), text)
            book.copy(entries = book.entries.filter { TopicWish.isDate(it.folge) && it.kapitel >= 1 })
        } catch (e: SerializationException) {
            WishBook()
        } catch (e: IllegalArgumentException) {
            WishBook()
        }
    }
}

/** Ablage des Buchs. [update] ist unteilbar und gibt den neuen Stand zurück. */
interface WishStore {
    val book: WishBook
    fun update(change: (WishBook) -> WishBook): WishBook
}
