package io.github.computerhof.kipodcast.core

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoUpdateTest {
    private val minute = 60_000L
    private val hour = 60 * minute
    private val now = 1_000 * hour
    private val installed = SemVer(0, 5, 7)
    private val newer = SemVer(0, 5, 8)

    private fun checked(agoMs: Long, found: SemVer? = null) =
        UpdateLog(attemptMs = now - agoMs, successMs = now - agoMs, found = found)

    private fun due(trigger: UpdateTrigger, network: UpdateNetwork, log: UpdateLog, pending: Boolean = false) =
        AutoUpdate.shouldCheck(trigger, network, log, pending, now)

    // ---------- Wann gesucht wird ----------

    @Test
    fun `wer die App taeglich oeffnet, bekommt trotzdem eine Suche im Hintergrund`() {
        // Geöffnet jeden Morgen um 7 Uhr (jedes Öffnen sucht), dazwischen stündliche Hintergrundläufe.
        var log = UpdateLog()
        var background = 0
        for (clock in 7L..(7L + 7 * 24)) {
            val nowMs = clock * hour
            val trigger = if (clock % 24 == 7L) UpdateTrigger.OPENED else UpdateTrigger.BACKGROUND
            if (!AutoUpdate.shouldCheck(trigger, UpdateNetwork.WIFI, log, pending = false, nowMs = nowMs)) continue
            if (trigger == UpdateTrigger.BACKGROUND) background++
            log = UpdateLog(attemptMs = nowMs, successMs = nowMs)
        }
        assertTrue("Suchen im Hintergrund in einer Woche: $background", background >= 7 * 6)
    }

    @Test
    fun `der Hintergrundlauf sucht alle paar Stunden, nicht bei jedem Lauf`() {
        assertTrue(due(UpdateTrigger.BACKGROUND, UpdateNetwork.WIFI, checked(3 * hour)))
        assertFalse(due(UpdateTrigger.BACKGROUND, UpdateNetwork.WIFI, checked(2 * hour)))
    }

    @Test
    fun `beim Oeffnen im WLAN wird sofort gesucht, nicht erst nach einer Stunde`() {
        assertTrue(due(UpdateTrigger.OPENED, UpdateNetwork.WIFI, checked(10 * minute)))
        assertFalse(due(UpdateTrigger.OPENED, UpdateNetwork.WIFI, checked(1 * minute)))
    }

    @Test
    fun `beim Oeffnen ohne WLAN bleibt es bei einer Suche je Stunde`() {
        for (network in listOf(UpdateNetwork.NO_WIFI, UpdateNetwork.METERED_WIFI)) {
            assertFalse(due(UpdateTrigger.OPENED, network, checked(10 * minute)))
            assertTrue(due(UpdateTrigger.OPENED, network, checked(hour)))
        }
    }

    @Test
    fun `eine gefundene, nicht geladene Version wartet im WLAN nicht auf die naechste Suche`() {
        val log = checked(1 * minute, found = newer)
        assertTrue(due(UpdateTrigger.OPENED, UpdateNetwork.WIFI, log, pending = true))
        assertTrue(due(UpdateTrigger.BACKGROUND, UpdateNetwork.WIFI, log, pending = true))
        assertFalse(due(UpdateTrigger.BACKGROUND, UpdateNetwork.NO_WIFI, log, pending = true))
    }

    @Test
    fun `nie gesucht, zurueckgestellte Uhr und der Knopf suchen immer`() {
        assertTrue(due(UpdateTrigger.BACKGROUND, UpdateNetwork.WIFI, UpdateLog()))
        assertTrue(due(UpdateTrigger.BACKGROUND, UpdateNetwork.WIFI, checked(-5 * hour)))
        assertTrue(due(UpdateTrigger.BUTTON, UpdateNetwork.NO_WIFI, checked(0)))
    }

    @Test
    fun `begrenzt GitHub die Abfragen, pausiert die Suche eine Stunde, der Knopf nicht`() {
        fun limited(agoMs: Long) = UpdateLog(attemptMs = now - agoMs, fault = UpdateFault.LIMIT, faultMs = now - agoMs)
        assertFalse(due(UpdateTrigger.OPENED, UpdateNetwork.WIFI, limited(10 * minute)))
        assertFalse(due(UpdateTrigger.BACKGROUND, UpdateNetwork.WIFI, limited(59 * minute), pending = true))
        assertTrue(due(UpdateTrigger.OPENED, UpdateNetwork.WIFI, limited(hour)))
        assertTrue(due(UpdateTrigger.BUTTON, UpdateNetwork.WIFI, limited(minute)))
    }

    // ---------- Wo geladen wird ----------

    @Test
    fun `von selbst geladen wird nur im ungetakteten WLAN`() {
        for (network in UpdateNetwork.entries) {
            assertEquals(network.name, network == UpdateNetwork.WIFI, AutoUpdate.mayLoad(enabled = true, network = network))
            assertFalse(network.name, AutoUpdate.mayLoad(enabled = false, network = network))
        }
    }

    @Test
    fun `Mobilfunk zaehlt nie als WLAN, auch nicht mit unbegrenztem Tarif`() {
        fun network(online: Boolean = true, cellular: Boolean = false, wifi: Boolean = false, metered: Boolean = false) =
            AutoUpdate.network(online, cellular, wifi, metered)
        assertEquals(UpdateNetwork.NO_WIFI, network(cellular = true, metered = true))
        assertEquals(UpdateNetwork.NO_WIFI, network(cellular = true, metered = false))
        // VPN über Mobilfunk und WLAN zugleich: im Zweifel nicht laden.
        assertEquals(UpdateNetwork.NO_WIFI, network(cellular = true, wifi = true))
        assertEquals(UpdateNetwork.NO_WIFI, network())
        assertEquals(UpdateNetwork.WIFI, network(wifi = true))
        assertEquals(UpdateNetwork.METERED_WIFI, network(wifi = true, metered = true))
        assertEquals(UpdateNetwork.OFFLINE, network(online = false, wifi = true))
    }

    // ---------- Was noch zu laden ist ----------

    @Test
    fun `gefunden und nicht geladen bleibt gemerkt, bis die Version bereitliegt oder installiert ist`() {
        val log = checked(hour, found = newer)
        assertTrue(AutoUpdate.pending(log, installed, ready = null, nowMs = now))
        assertFalse(AutoUpdate.pending(log, installed, ready = newer, nowMs = now))
        assertFalse(AutoUpdate.pending(log, installed, ready = SemVer(0, 6, 0), nowMs = now))
        assertFalse(AutoUpdate.pending(log, installed = newer, ready = null, nowMs = now))
        assertFalse(AutoUpdate.pending(checked(hour), installed, ready = null, nowMs = now))
        // Ein Fehler beim Laden ändert daran nichts.
        val failed = log.copy(fault = UpdateFault.NETWORK, faultMs = now)
        assertTrue(AutoUpdate.pending(failed, installed, ready = null, nowMs = now))
    }

    @Test
    fun `eine verworfene Datei wird nicht bei jedem Oeffnen neu geladen`() {
        fun rejected(agoMs: Long) = checked(agoMs, found = newer).copy(fault = UpdateFault.REJECTED, faultMs = now - agoMs)
        assertFalse(AutoUpdate.pending(rejected(hour), installed, ready = null, nowMs = now))
        assertTrue(AutoUpdate.pending(rejected(24 * hour), installed, ready = null, nowMs = now))
    }

    // ---------- Was die Zeile sagt ----------

    private fun summary(
        log: UpdateLog,
        ready: SemVer? = null,
        enabled: Boolean = true,
        network: UpdateNetwork = UpdateNetwork.WIFI,
    ) = AutoUpdate.summary(log, installed, ready, enabled, network)

    @Test
    fun `die Zeile nennt den Grund, warum nicht geladen ist`() {
        val log = checked(hour, found = newer)
        fun waiting(reason: UpdateStatus.Reason) = UpdateStatus.Waiting(newer, reason)
        assertEquals(waiting(UpdateStatus.Reason.NO_WIFI), summary(log, network = UpdateNetwork.NO_WIFI))
        assertEquals(waiting(UpdateStatus.Reason.METERED_WIFI), summary(log, network = UpdateNetwork.METERED_WIFI))
        assertEquals(waiting(UpdateStatus.Reason.OFFLINE), summary(log, network = UpdateNetwork.OFFLINE))
        assertEquals(waiting(UpdateStatus.Reason.SWITCHED_OFF), summary(log, enabled = false))
        assertEquals(waiting(UpdateStatus.Reason.STARTING), summary(log))
    }

    @Test
    fun `die Zeile nennt das Ergebnis`() {
        assertEquals(UpdateStatus.Never, summary(UpdateLog()))
        assertEquals(UpdateStatus.UpToDate, summary(checked(hour)))
        assertEquals(UpdateStatus.UpToDate, summary(checked(hour, found = installed)))
        assertEquals(UpdateStatus.Loaded(newer), summary(checked(hour, found = newer), ready = newer))
        val load = checked(hour, found = newer).copy(fault = UpdateFault.TLS, faultMs = now)
        assertEquals(UpdateStatus.LoadFailed(newer, UpdateFault.TLS), summary(load))
        // Gescheiterte Suche: auch wenn von früher noch eine Version bekannt ist.
        val search = load.copy(attemptMs = now)
        assertEquals(UpdateStatus.CheckFailed(UpdateFault.TLS), summary(search))
    }

    @Test
    fun `ordnet Fehler ein`() {
        assertEquals(UpdateFault.LIMIT, UpdateFault.of(IOException("HTTP 403"), 403))
        assertEquals(UpdateFault.LIMIT, UpdateFault.of(IOException("HTTP 429"), 429))
        assertEquals(UpdateFault.SERVER, UpdateFault.of(IOException("HTTP 502"), 502))
        assertEquals(UpdateFault.TLS, UpdateFault.of(SSLHandshakeException("Trust anchor for certification path not found"), null))
        assertEquals(UpdateFault.NETWORK, UpdateFault.of(UnknownHostException("api.github.com"), null))
        assertEquals(UpdateFault.NETWORK, UpdateFault.of(SocketTimeoutException(), null))
    }
}
