package io.github.computerhof.kipodcast.core

/** Seiten der Einstellungen. [HOME] ist die Übersicht; alle anderen liegen genau eine Ebene darunter. */
enum class SettingsPage { HOME, DOWNLOADS, EPISODES, PLAYBACK, WISHES, APPEARANCE, UPDATE, ABOUT }

/** Regeln für den Weg durch die Einstellungen. */
object SettingsNavigation {
    /** Seite nach „Zurück“; `null` heißt: die Einstellungen verlassen (zum Player). */
    fun back(page: SettingsPage): SettingsPage? = if (page == SettingsPage.HOME) null else SettingsPage.HOME

    /**
     * Seite, nachdem „Einstellungen“ in der Leiste unten angetippt wurde. Aus einem anderen Bereich geht es dort
     * weiter, wo man war; wer schon in den Einstellungen ist ([inSettings]), kommt zur Übersicht.
     */
    fun onTabSelected(page: SettingsPage, inSettings: Boolean): SettingsPage = if (inSettings) SettingsPage.HOME else page

    /**
     * Seite, die tatsächlich zu sehen ist. Auf dem Außendisplay gibt es kein „Mehr dazu“ ([offersWishes] ist dann
     * falsch); war dessen Seite offen, steht dort die Übersicht, und nach dem Aufklappen wieder die Seite.
     */
    fun shown(page: SettingsPage, offersWishes: Boolean): SettingsPage =
        if (page == SettingsPage.WISHES && !offersWishes) SettingsPage.HOME else page
}
