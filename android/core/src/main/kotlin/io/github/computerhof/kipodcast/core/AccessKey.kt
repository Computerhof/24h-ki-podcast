package io.github.computerhof.kipodcast.core

import java.time.DateTimeException
import java.time.LocalDate

/** Warum ein eingegebener Text nicht als Schlüssel angenommen wird. */
enum class KeyRejection { EMPTY, CLASSIC, NOT_A_KEY, MALFORMED }

/**
 * Fein abgestufter GitHub-Schlüssel (`github_pat_…`) für den Briefkasten. [toString] verrät ihn nie; an den Wert
 * kommt nur, wer ihn mit [reveal] ausdrücklich verlangt (Anfrage an GitHub, verschlüsseltes Speichern).
 */
class AccessKey private constructor(private val secret: String) {
    fun reveal(): String = secret

    override fun toString(): String = "AccessKey(***)"

    sealed interface Check {
        class Valid(val key: AccessKey) : Check
        data class Rejected(val reason: KeyRejection) : Check
    }

    companion object {
        private const val PREFIX = "github_pat_"

        /**
         * Nur diese Zeichen kommen in einem Schlüssel vor. Die Prüfung ist auch Schutz: Bei einem unerlaubten
         * Zeichen im Kopf einer Anfrage nennt die HTTP-Bibliothek den ganzen Wert in ihrer Fehlermeldung.
         */
        private val pattern = Regex("github_pat_[A-Za-z0-9_]{20,240}")
        private val classicPrefixes = listOf("ghp_", "gho_", "ghu_", "ghs_", "ghr_")
        private val classicHex = Regex("[0-9a-fA-F]{40}")

        /** Prüft die Eingabe; Leerraum am Rand (vom Kopieren) stört nicht. */
        fun check(input: String): Check {
            val text = input.trim()
            return when {
                text.isEmpty() -> Check.Rejected(KeyRejection.EMPTY)
                classicPrefixes.any(text::startsWith) || classicHex.matches(text) -> Check.Rejected(KeyRejection.CLASSIC)
                !text.startsWith(PREFIX) -> Check.Rejected(KeyRejection.NOT_A_KEY)
                !pattern.matches(text) -> Check.Rejected(KeyRejection.MALFORMED)
                else -> Check.Valid(AccessKey(text))
            }
        }

        /** Ablaufdatum aus der Antwort von GitHub, z. B. `2027-12-31 10:00:00 UTC`; `null`, wenn es fehlt. */
        fun parseExpiry(header: String?): LocalDate? = try {
            header?.trim()?.take(10)?.let(LocalDate::parse)
        } catch (e: DateTimeException) {
            null
        }
    }
}
