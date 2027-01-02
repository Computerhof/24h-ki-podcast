package io.github.computerhof.kipodcast.core

/** Nächster Schritt, wenn ein Update installiert werden soll und die Erlaubnis dazu fehlen kann. */
enum class PermissionStep {
    /** Die Erlaubnis ist da: Installation beginnen, mit der schon geladenen APK. */
    INSTALL,

    /** Die Erlaubnis fehlt: die Systemeinstellung für genau diese App öffnen, mit einem kurzen Hinweis. */
    OPEN_SETTINGS,

    /**
     * Samsung: Die Erlaubnis fehlt, und der Auto Blocker sperrt sie womöglich. Erst die Anleitung zum Auto Blocker
     * in der App zeigen und von dort hinführen; die Erlaubnis für diese App kommt danach.
     */
    GUIDE_AUTO_BLOCKER,

    /** Zurück aus der Systemeinstellung, die Erlaubnis ist weiter aus: das erklären, statt still nichts zu tun. */
    EXPLAIN_DENIED,

    /** Das Ja des Nutzers gilt nicht mehr, weil keine geprüfte APK mehr bereitliegt: vergessen. */
    FORGET,

    /** Nichts zu tun. */
    NONE,
}

/**
 * Regeln für die Erlaubnis „Unbekannte Apps installieren“ beim Selbst-Update.
 *
 * Geprüft wird bei **jeder** Installation, nicht nur bei der ersten: Manche Telefone nehmen die Erlaubnis
 * nach kurzer Zeit von selbst wieder weg (gemeldet vom Galaxy Z Flip 6 mit One UI). Fehlt sie, führt die
 * App direkt zur passenden Systemeinstellung. Kommt der Nutzer zurück und die Erlaubnis ist an, geht die
 * Installation ohne weiteres Tippen weiter; ist sie weiter aus, sagt die App das.
 *
 * Das Ja des Nutzers wird dabei gemerkt (höchstens [InstallStatus.CONSENT_VALID_MS]), weil das System die
 * App beenden kann, sobald die Erlaubnis umgeschaltet wird.
 */
object InstallPermission {
    /**
     * Der Nutzer hat „Installieren“ gewählt (Hinweis-Karte, Benachrichtigung, Einstellungen oder
     * „Erneut versuchen“).
     *
     * @param canInstall darf die App jetzt Pakete installieren?
     * @param samsung kann es einen Auto Blocker geben ([AutoBlocker.applies])?
     */
    fun onRequest(canInstall: Boolean, samsung: Boolean = false): PermissionStep = when {
        canInstall -> PermissionStep.INSTALL
        // Bei eingeschaltetem Auto Blocker ist „Unbekannte Apps installieren“ gesperrt (Samsung-Support zum Flip 6):
        // Die Führung dorthin allein endete vor einem ausgegrauten Schalter.
        samsung -> PermissionStep.GUIDE_AUTO_BLOCKER
        else -> PermissionStep.OPEN_SETTINGS
    }

    /**
     * Die Oberfläche der App ist wieder zu sehen.
     *
     * @param consentPending wartet ein noch gültiges Ja des Nutzers auf die Erlaubnis?
     * @param canInstall darf die App jetzt Pakete installieren?
     * @param ready liegt die geprüfte APK noch bereit?
     * @param returned kommt die App aus der Systemeinstellung zurück – oder ist sie neu gestartet, nachdem
     *   das System sie dort beendet hat? Solange die Einstellung noch gar nicht offen war (etwa beim Start
     *   aus der Benachrichtigung), wird nicht schon über eine fehlende Erlaubnis geklagt.
     * @param stage welche Systemeinstellung zuletzt geöffnet wurde
     */
    fun onResume(
        consentPending: Boolean,
        canInstall: Boolean,
        ready: Boolean,
        returned: Boolean,
        stage: SettingsStage = SettingsStage.UNKNOWN_APPS,
    ): PermissionStep = when {
        !consentPending -> PermissionStep.NONE
        !ready -> PermissionStep.FORGET
        canInstall -> PermissionStep.INSTALL
        !returned -> PermissionStep.NONE
        // Vom Auto Blocker zurück: Jetzt fehlt womöglich nur noch die Erlaubnis für diese App.
        stage == SettingsStage.AUTO_BLOCKER -> PermissionStep.OPEN_SETTINGS
        else -> PermissionStep.EXPLAIN_DENIED
    }
}
