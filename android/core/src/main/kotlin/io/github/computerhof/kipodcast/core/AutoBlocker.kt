package io.github.computerhof.kipodcast.core

/** Wohin die App führt, damit der Nutzer Samsungs Auto Blocker selbst ausschalten (oder wieder einschalten) kann. */
enum class AutoBlockerTarget {
    /** Direkt auf die Seite „Auto Blocker“ – nur, wenn das Gerät eine solche Seite anbietet. */
    DIRECT,

    /** „Sicherheit und Datenschutz“; dort steht „Auto Blocker“. */
    SECURITY,

    /** Die Einstellungen; von dort über „Sicherheit und Datenschutz“ oder die Suche. */
    SETTINGS,

    /** Nichts lässt sich öffnen: nur die Anleitung in Worten. */
    NONE,
}

/** Welche Systemeinstellung die App zuletzt für ein Update geöffnet hat. */
enum class SettingsStage {
    /** „Unbekannte Apps installieren“ für diese App (jedes Gerät). */
    UNKNOWN_APPS,

    /** Samsungs Auto Blocker (nur Samsung). */
    AUTO_BLOCKER,
}

/**
 * Regeln zu Samsungs **Auto Blocker** („Einstellungen → Sicherheit und Datenschutz → Auto Blocker“).
 *
 * Belegt (Samsung-Support): Ist er an, verhindert er Installationen aus anderen Quellen als den zugelassenen
 * Stores, Apps aus solchen Quellen lassen sich nicht aktualisieren, und auf dem Galaxy Z Flip 6/Fold 6 ist das
 * Menü „Unbekannte Apps installieren“ gesperrt. Auf Geräten, die mit One UI 6.1.1 erschienen sind (darunter der
 * Flip 6), ist er ab Werk an.
 *
 * Nicht belegt: Samsung nennt weder eine Schnittstelle, die den Zustand verrät, noch eine Absicht (Intent), die
 * direkt zum Auto Blocker führt, noch den Status, den eine gesperrte Installation meldet. Die App kann ihn also
 * nicht abfragen – sie führt nur hin und erklärt. Sie schaltet ihn nie selbst aus und umgeht ihn nicht.
 */
object AutoBlocker {
    /**
     * Kann es auf diesem Gerät einen Auto Blocker geben? Er gehört zu One UI ab 6.0 (Android 14); die App verlangt
     * ohnehin Android 14, also zählt nur der Hersteller.
     */
    fun applies(manufacturer: String?): Boolean = manufacturer.equals("samsung", ignoreCase = true)

    /** Wohin es geht: direkt, wenn möglich; sonst „Sicherheit und Datenschutz“; sonst die Einstellungen. */
    fun target(directResolvable: Boolean, securityResolvable: Boolean, settingsResolvable: Boolean): AutoBlockerTarget = when {
        directResolvable -> AutoBlockerTarget.DIRECT
        securityResolvable -> AutoBlockerTarget.SECURITY
        settingsResolvable -> AutoBlockerTarget.SETTINGS
        else -> AutoBlockerTarget.NONE
    }

    /**
     * Könnte der Auto Blocker hinter diesem Ausgang einer Installation stecken? Dann zeigt die Fehlerkarte den
     * Weg zu ihm. Welchen Status Samsung meldet, ist nicht dokumentiert; gezählt wird deshalb jeder Ausgang, den
     * eine Sperre erzeugen kann, nicht aber Ausgänge mit klar anderer Ursache (Datei, Schlüssel, Speicher).
     */
    fun suspectedIn(status: Int, samsung: Boolean): Boolean = samsung && InstallOutcome.of(status) in SUSPECT

    /**
     * Ausgänge, hinter denen eine Sperre stecken kann: ausdrücklich blockiert; abgebrochen (eine Sperre und das
     * Ablehnen der Rückfrage sehen für die App womöglich gleich aus); Fehler ohne Einordnung; Sitzung ohne Ergebnis
     * verschwunden.
     */
    private val SUSPECT = setOf(InstallOutcome.BLOCKED, InstallOutcome.ABORTED, InstallOutcome.FAILURE, InstallOutcome.NO_RESULT)

    /**
     * Nach einem gelungenen Update einmal daran erinnern, den Auto Blocker wieder einzuschalten? Auf Samsung ja:
     * Apps aus fremden Quellen lassen sich bei eingeschaltetem Auto Blocker nicht aktualisieren. Ist das Update
     * gelungen, war er also aus – egal, ob die App dorthin geführt hat oder der Nutzer von selbst.
     */
    fun remindAfterInstall(success: Boolean, samsung: Boolean): Boolean = success && samsung
}
