package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Samsungs Auto Blocker: hinführen, nie selbst umschalten. Geräte anderer Hersteller bleiben wie bisher. */
class AutoBlockerTest {
    // ---------- Gerät ----------

    @Test
    fun `Samsung-Geraete koennen einen Auto Blocker haben - gleich wie geschrieben`() {
        assertTrue(AutoBlocker.applies("samsung"))
        assertTrue(AutoBlocker.applies("Samsung"))
        assertTrue(AutoBlocker.applies("SAMSUNG"))
    }

    @Test
    fun `kein Samsung - kein Auto Blocker`() {
        assertFalse(AutoBlocker.applies("Google"))
        assertFalse(AutoBlocker.applies("Xiaomi"))
        assertFalse(AutoBlocker.applies(""))
        assertFalse(AutoBlocker.applies(null))
    }

    // ---------- Ziel ----------

    @Test
    fun `auffloesbar - direkt zum Auto Blocker`() {
        assertEquals(AutoBlockerTarget.DIRECT, AutoBlocker.target(directResolvable = true, securityResolvable = true, settingsResolvable = true))
        assertEquals(AutoBlockerTarget.DIRECT, AutoBlocker.target(directResolvable = true, securityResolvable = false, settingsResolvable = false))
    }

    @Test
    fun `nicht aufloesbar - Sicherheit und Datenschutz`() {
        assertEquals(AutoBlockerTarget.SECURITY, AutoBlocker.target(directResolvable = false, securityResolvable = true, settingsResolvable = true))
    }

    @Test
    fun `auch die Sicherheitsseite fehlt - Einstellungen`() {
        assertEquals(AutoBlockerTarget.SETTINGS, AutoBlocker.target(directResolvable = false, securityResolvable = false, settingsResolvable = true))
    }

    @Test
    fun `nichts laesst sich oeffnen - nur die Anleitung`() {
        assertEquals(AutoBlockerTarget.NONE, AutoBlocker.target(directResolvable = false, securityResolvable = false, settingsResolvable = false))
    }

    // ---------- Tippen auf „Installieren“ ----------

    @Test
    fun `Samsung ohne Erlaubnis - erst die Anleitung zum Auto Blocker`() {
        assertEquals(PermissionStep.GUIDE_AUTO_BLOCKER, InstallPermission.onRequest(canInstall = false, samsung = true))
    }

    @Test
    fun `Samsung mit Erlaubnis - gleich installieren`() {
        assertEquals(PermissionStep.INSTALL, InstallPermission.onRequest(canInstall = true, samsung = true))
    }

    @Test
    fun `kein Samsung ohne Erlaubnis - unveraendert direkt zu Unbekannte Apps installieren`() {
        assertEquals(PermissionStep.OPEN_SETTINGS, InstallPermission.onRequest(canInstall = false, samsung = false))
        assertEquals(PermissionStep.OPEN_SETTINGS, InstallPermission.onRequest(canInstall = false))
    }

    // ---------- Rückkehr in die App ----------

    @Test
    fun `zurueck vom Auto Blocker mit Erlaubnis - das Update geht weiter`() {
        assertEquals(
            PermissionStep.INSTALL,
            InstallPermission.onResume(consentPending = true, canInstall = true, ready = true, returned = true, stage = SettingsStage.AUTO_BLOCKER),
        )
    }

    @Test
    fun `zurueck vom Auto Blocker ohne Erlaubnis - weiter zu Unbekannte Apps installieren`() {
        // Der Auto Blocker ist jetzt (hoffentlich) aus; die Erlaubnis für diese App fehlt noch.
        assertEquals(
            PermissionStep.OPEN_SETTINGS,
            InstallPermission.onResume(consentPending = true, canInstall = false, ready = true, returned = true, stage = SettingsStage.AUTO_BLOCKER),
        )
    }

    @Test
    fun `zurueck von Unbekannte Apps installieren ohne Erlaubnis - Hinweis wie bisher`() {
        assertEquals(
            PermissionStep.EXPLAIN_DENIED,
            InstallPermission.onResume(consentPending = true, canInstall = false, ready = true, returned = true, stage = SettingsStage.UNKNOWN_APPS),
        )
    }

    @Test
    fun `bevor der Auto Blocker offen war wird nichts weitergefuehrt`() {
        assertEquals(
            PermissionStep.NONE,
            InstallPermission.onResume(consentPending = true, canInstall = false, ready = true, returned = false, stage = SettingsStage.AUTO_BLOCKER),
        )
    }

    // ---------- Installation abgelehnt ----------

    @Test
    fun `Samsung - eine Sperre kann hinter Blockiert, Abbruch, Fehler und fehlendem Ergebnis stecken`() {
        for (outcome in listOf(InstallOutcome.BLOCKED, InstallOutcome.ABORTED, InstallOutcome.FAILURE, InstallOutcome.NO_RESULT)) {
            assertTrue(outcome.name, AutoBlocker.suspectedIn(outcome.code, samsung = true))
        }
    }

    @Test
    fun `Samsung - klar andere Ursachen zeigen den Auto Blocker nicht`() {
        val others = listOf(
            InstallOutcome.SUCCESS, InstallOutcome.PENDING_USER_ACTION, InstallOutcome.INVALID, InstallOutcome.CONFLICT,
            InstallOutcome.STORAGE, InstallOutcome.INCOMPATIBLE, InstallOutcome.NOT_STARTED, InstallOutcome.REJECTED,
        )
        for (outcome in others) assertFalse(outcome.name, AutoBlocker.suspectedIn(outcome.code, samsung = true))
    }

    @Test
    fun `kein Samsung - abgelehnte Installation zeigt keinen Auto Blocker`() {
        for (outcome in InstallOutcome.entries) assertFalse(outcome.name, AutoBlocker.suspectedIn(outcome.code, samsung = false))
    }

    // ---------- Nach der Installation ----------

    @Test
    fun `Samsung - nach dem Update einmal an das Wiedereinschalten erinnern`() {
        assertTrue(AutoBlocker.remindAfterInstall(success = true, samsung = true))
    }

    @Test
    fun `keine Erinnerung ohne Erfolg oder ohne Samsung`() {
        assertFalse(AutoBlocker.remindAfterInstall(success = false, samsung = true))
        assertFalse(AutoBlocker.remindAfterInstall(success = true, samsung = false))
    }
}
