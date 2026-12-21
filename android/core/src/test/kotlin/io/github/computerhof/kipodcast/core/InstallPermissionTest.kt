package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Test

class InstallPermissionTest {
    @Test
    fun `mit Erlaubnis beginnt die Installation sofort`() {
        assertEquals(PermissionStep.INSTALL, InstallPermission.onRequest(canInstall = true))
    }

    @Test
    fun `ohne Erlaubnis geht es direkt zur Systemeinstellung`() {
        assertEquals(PermissionStep.OPEN_SETTINGS, InstallPermission.onRequest(canInstall = false))
    }

    @Test
    fun `jede Installation prueft neu - auch wenn die Erlaubnis beim letzten Mal da war`() {
        // Das Telefon nimmt die Erlaubnis zwischen zwei Updates wieder weg: Die Regel hat kein Gedächtnis.
        val first = InstallPermission.onRequest(canInstall = true)
        val second = InstallPermission.onRequest(canInstall = false)
        assertEquals(PermissionStep.INSTALL, first)
        assertEquals(PermissionStep.OPEN_SETTINGS, second)
    }

    @Test
    fun `zurueck mit Erlaubnis geht die Installation ohne erneutes Tippen weiter`() {
        assertEquals(
            PermissionStep.INSTALL,
            InstallPermission.onResume(consentPending = true, canInstall = true, ready = true, returned = true),
        )
    }

    @Test
    fun `auch nach einem Neustart durch das System geht es weiter`() {
        // Das System beendet die App beim Umschalten; beim Neustart zählt das gemerkte Ja.
        assertEquals(
            PermissionStep.INSTALL,
            InstallPermission.onResume(consentPending = true, canInstall = true, ready = true, returned = false),
        )
    }

    @Test
    fun `zurueck ohne Erlaubnis gibt es einen Hinweis statt stillen Nichtstuns`() {
        assertEquals(
            PermissionStep.EXPLAIN_DENIED,
            InstallPermission.onResume(consentPending = true, canInstall = false, ready = true, returned = true),
        )
    }

    @Test
    fun `bevor die Einstellung offen war wird nicht geklagt`() {
        // Start aus der Benachrichtigung: Die App wird sichtbar, die Einstellung öffnet sich erst danach.
        assertEquals(
            PermissionStep.NONE,
            InstallPermission.onResume(consentPending = true, canInstall = false, ready = true, returned = false),
        )
    }

    @Test
    fun `ohne Ja des Nutzers geschieht nichts - auch wenn die Erlaubnis da ist`() {
        for (canInstall in listOf(true, false)) {
            for (returned in listOf(true, false)) {
                assertEquals(
                    PermissionStep.NONE,
                    InstallPermission.onResume(consentPending = false, canInstall = canInstall, ready = true, returned = returned),
                )
            }
        }
    }

    @Test
    fun `liegt keine gepruefte APK mehr bereit wird das Ja vergessen`() {
        for (canInstall in listOf(true, false)) {
            assertEquals(
                PermissionStep.FORGET,
                InstallPermission.onResume(consentPending = true, canInstall = canInstall, ready = false, returned = true),
            )
        }
    }
}
