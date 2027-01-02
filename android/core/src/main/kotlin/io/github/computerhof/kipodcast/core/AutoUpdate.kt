package io.github.computerhof.kipodcast.core

import java.io.IOException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/** Das Netz, über das die App gerade ins Internet geht – soweit es für das Laden von Updates zählt. */
enum class UpdateNetwork {
    OFFLINE,

    /** WLAN (oder Netzwerkkabel), das nicht als getaktet gilt: Nur hier lädt die App von selbst. */
    WIFI,

    /** WLAN, das als getaktet gilt, etwa der Hotspot eines anderen Telefons. */
    METERED_WIFI,

    /** Mobilfunk – auch mit unbegrenztem Datentarif – oder ein Netz unbekannter Art. */
    NO_WIFI,
}

/** Anlass einer Suche nach Updates. */
enum class UpdateTrigger {
    /** Stündlicher Hintergrundlauf. */
    BACKGROUND,

    /** Die App ist gerade sichtbar geworden: geöffnet oder wieder nach vorn geholt. */
    OPENED,

    /** „Nach Updates suchen“. */
    BUTTON,
}

/** Warum Suche oder Download gescheitert sind, grob genug für eine kurze Zeile in den Einstellungen. */
enum class UpdateFault {
    /** Keine Antwort: kein Netz, Zeitüberschreitung, abgebrochene Verbindung. */
    NETWORK,

    /** Die Gegenstelle weist sich nicht wie erwartet aus, etwa weil eine Firewall TLS aufbricht. */
    TLS,

    /** GitHub nimmt von dieser Adresse gerade keine Abfragen mehr an (60 je Stunde ohne Konto). */
    LIMIT,

    /** GitHub antwortet mit einem anderen Fehler. */
    SERVER,

    /** Prüfsumme, Paket oder Signatur passen nicht; die Datei wurde verworfen. */
    REJECTED,
    ;

    companion object {
        /** @param httpStatus Statuscode, falls die Gegenstelle überhaupt geantwortet hat. */
        fun of(error: IOException, httpStatus: Int?): UpdateFault = when {
            httpStatus == 403 || httpStatus == 429 -> LIMIT
            httpStatus != null -> SERVER
            error is SSLHandshakeException || error is SSLPeerUnverifiedException -> TLS
            else -> NETWORK
        }
    }
}

/**
 * Was die App über die letzte Suche weiß; übersteht das Ende des Prozesses.
 *
 * @param attemptMs Zeitpunkt des letzten Versuchs, ob gelungen oder nicht (0 = nie)
 * @param successMs Zeitpunkt der letzten gelungenen Suche (0 = nie)
 * @param found höchste gefundene Version
 * @param fault woran Suche oder Download zuletzt gescheitert sind
 * @param faultMs wann das war
 */
data class UpdateLog(
    val attemptMs: Long = 0,
    val successMs: Long = 0,
    val found: SemVer? = null,
    val fault: UpdateFault? = null,
    val faultMs: Long = 0,
)

/** Kurzfassung für die Zeile unter „App-Update“: Ergebnis der letzten Suche und warum nichts geladen ist. */
sealed interface UpdateStatus {
    data object Never : UpdateStatus
    data object UpToDate : UpdateStatus
    data class CheckFailed(val fault: UpdateFault) : UpdateStatus
    data class Loaded(val version: SemVer) : UpdateStatus
    data class Waiting(val version: SemVer, val reason: Reason) : UpdateStatus

    /** Der Download ist gescheitert; die App versucht es von selbst wieder. */
    data class LoadFailed(val version: SemVer, val fault: UpdateFault) : UpdateStatus

    enum class Reason { SWITCHED_OFF, OFFLINE, NO_WIFI, METERED_WIFI, STARTING }
}

/** Regeln für das automatische Suchen und Laden von Updates: wann gesucht wird und in welchem Netz geladen. */
object AutoUpdate {
    private const val MINUTE_MS = 60 * 1000L
    private const val HOUR_MS = 60 * MINUTE_MS

    /**
     * Abstand der Suchen im Hintergrund. Er muss deutlich kürzer sein als ein Tag: Auch das Öffnen der App
     * zählt als Suche. Bei 24 Stunden (bis 0.6.0) kam der Hintergrundlauf nie an die Reihe, wenn jemand die
     * App täglich öffnet.
     */
    const val BACKGROUND_INTERVAL_MS = 3 * HOUR_MS

    /** Beim Öffnen im WLAN wird praktisch sofort gesucht; die Pause verhindert nur Serien beim Hin- und Herwechseln. */
    const val OPENED_WIFI_INTERVAL_MS = 5 * MINUTE_MS

    /** Beim Öffnen ohne WLAN genügt eine Suche je Stunde; geladen würde ohnehin nicht. */
    const val OPENED_INTERVAL_MS = HOUR_MS

    /** Begrenzt GitHub die Abfragen, pausiert die Suche so lange. */
    const val LIMIT_PAUSE_MS = HOUR_MS

    /** Eine verworfene Datei (Prüfsumme, Signatur) wird frühestens nach dieser Zeit von selbst neu geladen. */
    const val REJECTED_PAUSE_MS = 24 * HOUR_MS

    /** Ordnet ein Netz ein. Mobilfunk zählt nie als WLAN, auch wenn das System ihn als ungetaktet führt. */
    fun network(online: Boolean, cellular: Boolean, wifiOrCable: Boolean, metered: Boolean): UpdateNetwork = when {
        !online -> UpdateNetwork.OFFLINE
        cellular || !wifiOrCable -> UpdateNetwork.NO_WIFI
        metered -> UpdateNetwork.METERED_WIFI
        else -> UpdateNetwork.WIFI
    }

    /** Darf die App jetzt von selbst laden? */
    fun mayLoad(enabled: Boolean, network: UpdateNetwork): Boolean = enabled && network == UpdateNetwork.WIFI

    /**
     * Ist eine neuere Version bekannt, die noch geladen werden soll? Das gilt auch nach einem Neustart der App
     * und wenn das System die geladene Datei aus dem Cache geräumt hat.
     */
    fun pending(log: UpdateLog, installed: SemVer, ready: SemVer?, nowMs: Long): Boolean {
        val found = log.found ?: return false
        if (found <= installed || (ready != null && ready >= found)) return false
        return log.fault != UpdateFault.REJECTED || elapsed(nowMs, log.faultMs, REJECTED_PAUSE_MS)
    }

    /**
     * Soll jetzt gesucht werden?
     *
     * @param pending siehe [pending]
     */
    fun shouldCheck(trigger: UpdateTrigger, network: UpdateNetwork, log: UpdateLog, pending: Boolean, nowMs: Long): Boolean {
        if (trigger == UpdateTrigger.BUTTON) return true
        if (log.fault == UpdateFault.LIMIT && !elapsed(nowMs, log.faultMs, LIMIT_PAUSE_MS)) return false
        // Gefunden, aber noch nicht geladen: nicht auf die nächste fällige Suche warten.
        if (pending && network == UpdateNetwork.WIFI) return true
        val interval = when {
            trigger == UpdateTrigger.BACKGROUND -> BACKGROUND_INTERVAL_MS
            network == UpdateNetwork.WIFI -> OPENED_WIFI_INTERVAL_MS
            else -> OPENED_INTERVAL_MS
        }
        return elapsed(nowMs, log.successMs, interval)
    }

    /** Kurzfassung des Stands. [ready] ist die geladene, geprüfte Version. */
    fun summary(log: UpdateLog, installed: SemVer, ready: SemVer?, enabled: Boolean, network: UpdateNetwork): UpdateStatus {
        val found = log.found?.takeIf { it > installed }
        return when {
            ready != null -> UpdateStatus.Loaded(ready)
            log.attemptMs <= 0 -> UpdateStatus.Never
            // Die letzte Suche selbst ist gescheitert (jünger als die letzte gelungene).
            log.fault != null && log.attemptMs > log.successMs -> UpdateStatus.CheckFailed(log.fault)
            found == null -> UpdateStatus.UpToDate
            log.fault != null -> UpdateStatus.LoadFailed(found, log.fault)
            else -> UpdateStatus.Waiting(
                found,
                when {
                    !enabled -> UpdateStatus.Reason.SWITCHED_OFF
                    network == UpdateNetwork.OFFLINE -> UpdateStatus.Reason.OFFLINE
                    network == UpdateNetwork.NO_WIFI -> UpdateStatus.Reason.NO_WIFI
                    network == UpdateNetwork.METERED_WIFI -> UpdateStatus.Reason.METERED_WIFI
                    else -> UpdateStatus.Reason.STARTING
                },
            )
        }
    }

    /** Ist [intervalMs] seit [sinceMs] vergangen? Auch dann, wenn die Uhr zurückgestellt wurde oder [sinceMs] fehlt. */
    private fun elapsed(nowMs: Long, sinceMs: Long, intervalMs: Long): Boolean =
        sinceMs <= 0 || nowMs < sinceMs || nowMs - sinceMs >= intervalMs
}
