package io.github.computerhof.kipodcast.core

/**
 * Ausgang einer Installation. Die Werte ab −1 sind die des Systems (`PackageInstaller.STATUS_*`);
 * die darunter vergibt die App selbst für Fälle, in denen das System gar nichts meldet.
 */
enum class InstallOutcome(val code: Int, val constant: String) {
    /** Das System will den Nutzer selbst noch fragen; noch kein Ergebnis. */
    PENDING_USER_ACTION(-1, "STATUS_PENDING_USER_ACTION"),
    SUCCESS(0, "STATUS_SUCCESS"),

    /** Fehler ohne nähere Einordnung. */
    FAILURE(1, "STATUS_FAILURE"),

    /** Vom Gerät verhindert, z. B. durch eine Richtlinie oder einen Schutzdienst. */
    BLOCKED(2, "STATUS_FAILURE_BLOCKED"),

    /** Abgebrochen: Der Nutzer hat die Rückfrage abgelehnt oder die Sitzung wurde verworfen. */
    ABORTED(3, "STATUS_FAILURE_ABORTED"),

    /** Die APK ist beschädigt oder unbrauchbar. */
    INVALID(4, "STATUS_FAILURE_INVALID"),

    /** Verträgt sich nicht mit der installierten App, z. B. anderer Schlüssel oder ältere Version. */
    CONFLICT(5, "STATUS_FAILURE_CONFLICT"),
    STORAGE(6, "STATUS_FAILURE_STORAGE"),

    /** Passt nicht zum Gerät (Android-Version, Prozessor). */
    INCOMPATIBLE(7, "STATUS_FAILURE_INCOMPATIBLE"),
    TIMEOUT(8, "STATUS_FAILURE_TIMEOUT"),

    /** Die Installationssitzung ist verschwunden, ohne dass das System ein Ergebnis gemeldet hat. */
    NO_RESULT(-100, "KEIN_ERGEBNIS"),

    /** Die APK ließ sich dem System gar nicht erst übergeben. */
    NOT_STARTED(-101, "NICHT_GESTARTET"),

    /** Die geladene APK hat die Prüfung unmittelbar vor der Installation nicht bestanden. */
    REJECTED(-102, "VERWORFEN"),
    ;

    /** Kommt dieser Wert vom System (und nicht von der App selbst)? */
    val fromSystem: Boolean get() = code >= PENDING_USER_ACTION.code

    companion object {
        fun of(code: Int): InstallOutcome? = entries.firstOrNull { it.code == code }
    }
}

/** Eine begonnene Installation und was aus ihr wurde – so, wie es über einen Neustart der App hinweg gemerkt wird. */
data class InstallAttempt(
    val version: SemVer,
    val startedMs: Long,
    /** Zuletzt gemeldeter Status; `null`, solange nichts gemeldet wurde. */
    val status: Int? = null,
    /** Text, den das System zum Status mitgibt (kann leer sein). */
    val message: String = "",
)

/** Was die App nach einem Neustart über die zuletzt begonnene Installation sagen kann. */
enum class InstallVerdict {
    /** Es gibt nichts zu berichten. */
    NONE,

    /** Die installierte Version ist die, die installiert werden sollte (oder neuer). */
    INSTALLED,

    /** Das System arbeitet noch daran oder wartet auf die Bestätigung des Nutzers. */
    RUNNING,

    /** Das System hat einen Fehler gemeldet. */
    FAILED,

    /** Die Sitzung ist weg, die alte Version noch da, und das System hat nichts gemeldet. */
    NO_RESULT,
}

/** Regeln zur Rückmeldung des Systems: Namen, Einordnung und was nach einem Neustart gilt. */
object InstallStatus {
    /** Name und Zahl eines Status, z. B. `STATUS_FAILURE_CONFLICT (5)`; unbekannte Werte bleiben lesbar. */
    fun label(code: Int): String = "${InstallOutcome.of(code)?.constant ?: "STATUS_UNBEKANNT"} ($code)"

    /**
     * Status samt Meldung des Systems in einer Zeile, für Anzeige und Protokoll:
     * `STATUS_FAILURE_CONFLICT (5): INSTALL_FAILED_UPDATE_INCOMPATIBLE: …`.
     */
    fun describe(code: Int, message: String?): String {
        val text = message.orEmpty().trim().replace(Regex("\\s+"), " ")
        return if (text.isEmpty()) label(code) else "${label(code)}: ${text.take(MAX_MESSAGE_LENGTH)}"
    }

    /** Ein endgültiges Ergebnis, das kein Erfolg ist. Unbekannte Werte zählen als Fehler. */
    fun isFailure(code: Int): Boolean =
        code != InstallOutcome.SUCCESS.code && code != InstallOutcome.PENDING_USER_ACTION.code

    /**
     * Ist die geladene APK nach diesem Ausgang unbrauchbar? Dann wird sie verworfen und neu geladen;
     * sonst bleibt sie für einen neuen Versuch liegen.
     */
    fun discardsDownload(code: Int): Boolean = when (InstallOutcome.of(code)) {
        InstallOutcome.INVALID, InstallOutcome.INCOMPATIBLE, InstallOutcome.REJECTED -> true
        else -> false
    }

    /**
     * Was aus [attempt] wurde, wenn die App neu startet. Maßgeblich ist zuerst, was tatsächlich
     * installiert ist – eine Erfolgsmeldung des Systems kann fehlen, weil es die App beim Ersetzen beendet.
     *
     * @param installed die jetzt installierte Version
     * @param sessionActive gibt es die abgeschickte Installationssitzung noch?
     */
    fun verdict(attempt: InstallAttempt?, installed: SemVer, sessionActive: Boolean): InstallVerdict = when {
        attempt == null -> InstallVerdict.NONE
        installed >= attempt.version -> InstallVerdict.INSTALLED
        attempt.status != null && isFailure(attempt.status) -> InstallVerdict.FAILED
        sessionActive -> InstallVerdict.RUNNING
        else -> InstallVerdict.NO_RESULT
    }

    /**
     * Das Ja des Nutzers gilt weiter, wenn die App zwischendurch beendet wurde (das System tut das,
     * sobald „Unbekannte Apps installieren“ umgeschaltet wird) – aber nur kurze Zeit, damit nicht
     * Tage später ungefragt installiert wird.
     */
    fun consentStillValid(givenMs: Long, nowMs: Long): Boolean =
        givenMs > 0 && nowMs >= givenMs && nowMs - givenMs <= CONSENT_VALID_MS

    const val CONSENT_VALID_MS = 15 * 60 * 1000L
    private const val MAX_MESSAGE_LENGTH = 300
}
