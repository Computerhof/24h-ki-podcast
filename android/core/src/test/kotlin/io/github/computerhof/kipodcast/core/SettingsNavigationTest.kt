package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsNavigationTest {
    private val subPages = SettingsPage.entries - SettingsPage.HOME

    @Test
    fun `Zurück führt von jeder Unterseite zur Übersicht und erst von dort hinaus`() {
        for (page in subPages) assertEquals(page.name, SettingsPage.HOME, SettingsNavigation.back(page))
        assertNull(SettingsNavigation.back(SettingsPage.HOME))
    }

    @Test
    fun `aus einem anderen Bereich bleibt die zuletzt offene Seite stehen`() {
        for (page in SettingsPage.entries) {
            assertEquals(page.name, page, SettingsNavigation.onTabSelected(page, inSettings = false))
        }
    }

    @Test
    fun `erneutes Antippen von Einstellungen führt zur Übersicht`() {
        for (page in SettingsPage.entries) {
            assertEquals(page.name, SettingsPage.HOME, SettingsNavigation.onTabSelected(page, inSettings = true))
        }
    }
}
