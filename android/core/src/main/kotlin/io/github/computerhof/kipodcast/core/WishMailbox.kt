package io.github.computerhof.kipodcast.core

import java.io.IOException
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Wie weit ein gesendeter Wunsch ist. Die Rückmeldung kommt vom Nachtlauf. */
@Serializable
enum class WishProgress {
    /** Liegt im Briefkasten und lässt sich zurücknehmen. */
    OPEN,

    /** Vom Nachtlauf als ungültig abgewiesen. */
    REJECTED,

    /** Für die nächste Folge eingeplant. */
    PLANNED,

    /** Die Vertiefung ist erschienen. */
    DONE,
    ;

    /** Eingeplantes und Erledigtes lässt sich nicht mehr zurücknehmen. */
    val removable: Boolean get() = this == OPEN || this == REJECTED
}

/** Ein Wunsch, wie er im Briefkasten liegt. */
data class MailboxWish(val id: Long, val authorId: Long, val wish: TopicWish, val progress: WishProgress)

enum class MailboxProblem {
    /** Der Schlüssel gilt nicht (mehr): abgelaufen, widerrufen oder falsch. */
    UNAUTHORIZED,

    /** Der Schlüssel gilt, darf aber nicht an den Briefkasten. */
    FORBIDDEN,

    /** Kein Netz, Zeitüberschreitung, Störung oder zu viele Anfragen: später noch einmal. */
    TEMPORARY,

    /** Unerwartete Antwort; ein sofortiger zweiter Versuch hilft nicht. */
    UNEXPECTED,
}

/** Trägt bewusst nur die Art des Fehlers und den Status, nie Inhalte der Anfrage oder Antwort. */
class MailboxException(val problem: MailboxProblem, val status: Int = 0) : IOException("Briefkasten: $problem ($status)")

/**
 * Briefkasten für Themenwünsche. Die Fachlogik kennt nur diese Schnittstelle. Alle Aufrufe blockieren und
 * werfen [MailboxException].
 */
interface WishMailbox {
    /** Prüft, ob [key] lesen und schreiben darf, ohne etwas zu hinterlassen; Ergebnis ist das Ablaufdatum. */
    fun check(key: AccessKey): LocalDate?

    /** Alle Wünsche im Briefkasten. */
    fun list(key: AccessKey): List<MailboxWish>

    fun send(key: AccessKey, wish: TopicWish): MailboxWish

    /** Kennung des Kontos, dem [key] gehört. */
    fun ownerId(key: AccessKey): Long

    /** Löscht den Eintrag [id]; ist er schon weg, ist das kein Fehler. */
    fun delete(key: AccessKey, id: Long)
}
