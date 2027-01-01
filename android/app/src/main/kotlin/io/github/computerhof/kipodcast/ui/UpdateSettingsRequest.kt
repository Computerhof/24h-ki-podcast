package io.github.computerhof.kipodcast.ui

import android.content.Intent

/** Anleitung zu Samsungs Auto Blocker, die die App gerade zeigt. */
enum class AutoBlockerGuide {
    /** Für das Update ausschalten; nach der Rückkehr geht das Update weiter. */
    TURN_OFF,

    /** Nach dem Update wieder einschalten (einmalige Erinnerung). */
    TURN_ON,
}

/** Eine Systemeinstellung, die die Oberfläche für den Updater öffnen soll (mit kurzem Hinweis). */
sealed interface SettingsRequest {
    /** „Unbekannte Apps installieren“ für diese App. */
    data object UnknownApps : SettingsRequest

    /** Der Weg zu Samsungs Auto Blocker; [guide] sagt, ob aus- oder wieder eingeschaltet werden soll. */
    data class AutoBlocker(val intent: Intent, val guide: AutoBlockerGuide) : SettingsRequest

    /** Kommt es nach der Rückkehr auf die Erlaubnis an (geht das Update dann weiter)? */
    val continuesUpdate: Boolean
        get() = this is UnknownApps || (this is AutoBlocker && guide == AutoBlockerGuide.TURN_OFF)
}
