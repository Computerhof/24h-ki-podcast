package io.github.computerhof.kipodcast.ui

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import io.github.computerhof.kipodcast.data.SettingsStore

/**
 * Sprache der Oberfläche. Die App ist auf Deutsch gedacht und folgt deshalb nicht von selbst der
 * Sprache des Telefons: Ohne eigene Wahl gilt Deutsch. Gewählt wird in den Einstellungen der App oder
 * in den System-Einstellungen („Sprache der App“); beides stellt dieselbe Angabe des Systems.
 */
enum class AppLanguage(val tag: String) {
    GERMAN("de"),
    ENGLISH("en"),

    /** Wie das Telefon: Englisch bei englischer Systemsprache, sonst Deutsch. */
    SYSTEM("");

    companion object {
        fun current(context: Context): AppLanguage {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            return when {
                locales.isEmpty -> SYSTEM
                locales[0].language == ENGLISH.tag -> ENGLISH
                else -> GERMAN
            }
        }

        /** Stellt die Sprache um; das System baut die Oberfläche danach neu auf. */
        fun set(context: Context, language: AppLanguage) {
            context.getSystemService(LocaleManager::class.java).applicationLocales =
                if (language == SYSTEM) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(language.tag)
        }

        /**
         * Einmalig beim ersten Start (auch nach dem Update von einer Version ohne Sprachwahl): Deutsch,
         * solange nichts gewählt ist. Wer danach „Wie das Gerät“ wählt, behält das.
         */
        fun applyDefault(context: Context, settings: SettingsStore) {
            if (settings.languageDefaultApplied) return
            settings.languageDefaultApplied = true
            if (current(context) == SYSTEM) set(context, GERMAN)
        }
    }
}
