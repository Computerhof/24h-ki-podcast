package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallStatusTest {
    private val old = SemVer(0, 1, 0)
    private val new = SemVer(0, 2, 1)

    @Test
    fun `jeder Status des Systems hat einen Namen und eine Zahl`() {
        // Die Zahlen sind die von android.content.pm.PackageInstaller (siehe InstallStatusContractTest in app).
        assertEquals("STATUS_PENDING_USER_ACTION (-1)", InstallStatus.label(-1))
        assertEquals("STATUS_SUCCESS (0)", InstallStatus.label(0))
        assertEquals("STATUS_FAILURE (1)", InstallStatus.label(1))
        assertEquals("STATUS_FAILURE_BLOCKED (2)", InstallStatus.label(2))
        assertEquals("STATUS_FAILURE_ABORTED (3)", InstallStatus.label(3))
        assertEquals("STATUS_FAILURE_INVALID (4)", InstallStatus.label(4))
        assertEquals("STATUS_FAILURE_CONFLICT (5)", InstallStatus.label(5))
        assertEquals("STATUS_FAILURE_STORAGE (6)", InstallStatus.label(6))
        assertEquals("STATUS_FAILURE_INCOMPATIBLE (7)", InstallStatus.label(7))
        assertEquals("STATUS_FAILURE_TIMEOUT (8)", InstallStatus.label(8))
    }

    @Test
    fun `ein unbekannter Status bleibt mit seiner Zahl lesbar und gilt als Fehler`() {
        assertNull(InstallOutcome.of(42))
        assertEquals("STATUS_UNBEKANNT (42)", InstallStatus.label(42))
        assertTrue(InstallStatus.isFailure(42))
    }

    @Test
    fun `die Zahlen der Ausgaenge sind eindeutig`() {
        assertEquals(InstallOutcome.entries.size, InstallOutcome.entries.map { it.code }.toSet().size)
        for (outcome in InstallOutcome.entries) assertEquals(outcome, InstallOutcome.of(outcome.code))
    }

    @Test
    fun `eigene Ausgaenge der App sind von denen des Systems zu unterscheiden`() {
        assertTrue(InstallOutcome.ABORTED.fromSystem)
        assertTrue(InstallOutcome.PENDING_USER_ACTION.fromSystem)
        assertFalse(InstallOutcome.NO_RESULT.fromSystem)
        assertFalse(InstallOutcome.NOT_STARTED.fromSystem)
        assertFalse(InstallOutcome.REJECTED.fromSystem)
    }

    @Test
    fun `Beschreibung nennt Status und Meldung des Systems`() {
        assertEquals(
            "STATUS_FAILURE_CONFLICT (5): INSTALL_FAILED_UPDATE_INCOMPATIBLE: signatures do not match",
            InstallStatus.describe(5, "INSTALL_FAILED_UPDATE_INCOMPATIBLE:  signatures\n do not match "),
        )
        assertEquals("STATUS_FAILURE_ABORTED (3)", InstallStatus.describe(3, null))
        assertEquals("STATUS_FAILURE_ABORTED (3)", InstallStatus.describe(3, "  "))
    }

    @Test
    fun `eine sehr lange Meldung wird gekuerzt`() {
        val text = InstallStatus.describe(1, "x".repeat(5000))
        assertEquals("STATUS_FAILURE (1): ".length + 300, text.length)
    }

    @Test
    fun `nur Erfolg und Rueckfrage sind kein Fehler`() {
        assertFalse(InstallStatus.isFailure(InstallOutcome.SUCCESS.code))
        assertFalse(InstallStatus.isFailure(InstallOutcome.PENDING_USER_ACTION.code))
        for (outcome in InstallOutcome.entries - InstallOutcome.SUCCESS - InstallOutcome.PENDING_USER_ACTION) {
            assertTrue(outcome.name, InstallStatus.isFailure(outcome.code))
        }
    }

    @Test
    fun `nur eine unbrauchbare APK wird verworfen`() {
        assertTrue(InstallStatus.discardsDownload(InstallOutcome.INVALID.code))
        assertTrue(InstallStatus.discardsDownload(InstallOutcome.INCOMPATIBLE.code))
        assertTrue(InstallStatus.discardsDownload(InstallOutcome.REJECTED.code))
        // Nach Abbruch, Sperre oder Platzmangel lohnt ein neuer Versuch mit derselben Datei.
        assertFalse(InstallStatus.discardsDownload(InstallOutcome.ABORTED.code))
        assertFalse(InstallStatus.discardsDownload(InstallOutcome.BLOCKED.code))
        assertFalse(InstallStatus.discardsDownload(InstallOutcome.STORAGE.code))
        assertFalse(InstallStatus.discardsDownload(InstallOutcome.CONFLICT.code))
        assertFalse(InstallStatus.discardsDownload(InstallOutcome.NO_RESULT.code))
        assertFalse(InstallStatus.discardsDownload(42))
    }

    @Test
    fun `ohne begonnene Installation gibt es nichts zu berichten`() {
        assertEquals(InstallVerdict.NONE, InstallStatus.verdict(null, old, sessionActive = false))
    }

    @Test
    fun `ist die neue Version installiert, war das Update erfolgreich - auch ohne Meldung des Systems`() {
        val attempt = InstallAttempt(new, startedMs = 1)
        assertEquals(InstallVerdict.INSTALLED, InstallStatus.verdict(attempt, new, sessionActive = false))
        assertEquals(InstallVerdict.INSTALLED, InstallStatus.verdict(attempt, SemVer(0, 3, 0), sessionActive = false))
    }

    @Test
    fun `was installiert ist, zaehlt mehr als ein gemeldeter Fehler`() {
        // Erster Versuch abgebrochen, danach von Hand installiert: Das Update ist da.
        val attempt = InstallAttempt(new, startedMs = 1, status = InstallOutcome.ABORTED.code)
        assertEquals(InstallVerdict.INSTALLED, InstallStatus.verdict(attempt, new, sessionActive = false))
    }

    @Test
    fun `ein gemeldeter Fehler bleibt ueber den Neustart hinweg sichtbar`() {
        val attempt = InstallAttempt(new, startedMs = 1, status = InstallOutcome.BLOCKED.code, message = "blocked")
        assertEquals(InstallVerdict.FAILED, InstallStatus.verdict(attempt, old, sessionActive = false))
        assertEquals(InstallVerdict.FAILED, InstallStatus.verdict(attempt, old, sessionActive = true))
    }

    @Test
    fun `solange die Sitzung besteht, laeuft die Installation oder wartet auf den Nutzer`() {
        assertEquals(
            InstallVerdict.RUNNING,
            InstallStatus.verdict(InstallAttempt(new, startedMs = 1), old, sessionActive = true),
        )
        val asked = InstallAttempt(new, startedMs = 1, status = InstallOutcome.PENDING_USER_ACTION.code)
        assertEquals(InstallVerdict.RUNNING, InstallStatus.verdict(asked, old, sessionActive = true))
    }

    @Test
    fun `Sitzung weg, alte Version noch da, nichts gemeldet - das ist ein Ergebnis und kein Schweigen`() {
        assertEquals(
            InstallVerdict.NO_RESULT,
            InstallStatus.verdict(InstallAttempt(new, startedMs = 1), old, sessionActive = false),
        )
        val asked = InstallAttempt(new, startedMs = 1, status = InstallOutcome.PENDING_USER_ACTION.code)
        assertEquals(InstallVerdict.NO_RESULT, InstallStatus.verdict(asked, old, sessionActive = false))
    }

    @Test
    fun `das Ja des Nutzers gilt eine Viertelstunde`() {
        val given = 1_000_000L
        assertTrue(InstallStatus.consentStillValid(given, given))
        assertTrue(InstallStatus.consentStillValid(given, given + 15 * 60 * 1000L))
        assertFalse(InstallStatus.consentStillValid(given, given + 15 * 60 * 1000L + 1))
    }

    @Test
    fun `kein Ja oder eine verstellte Uhr gelten nicht als Zustimmung`() {
        assertFalse(InstallStatus.consentStillValid(0, 5_000))
        assertFalse(InstallStatus.consentStillValid(10_000, 5_000))
    }
}
