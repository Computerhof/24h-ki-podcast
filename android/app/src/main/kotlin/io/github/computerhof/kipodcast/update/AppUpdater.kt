package io.github.computerhof.kipodcast.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import android.util.Log
import androidx.core.content.edit
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.core.AppRelease
import io.github.computerhof.kipodcast.core.AppUpdate
import io.github.computerhof.kipodcast.core.AutoUpdate
import io.github.computerhof.kipodcast.core.InstallAttempt
import io.github.computerhof.kipodcast.core.InstallOutcome
import io.github.computerhof.kipodcast.core.InstallStatus
import io.github.computerhof.kipodcast.core.InstallVerdict
import io.github.computerhof.kipodcast.core.SemVer
import io.github.computerhof.kipodcast.core.SettingsStage
import io.github.computerhof.kipodcast.core.UpdateFault
import io.github.computerhof.kipodcast.core.UpdateLog
import io.github.computerhof.kipodcast.data.HttpStatusException
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Was der Selbst-Updater gerade weiß oder tut. */
sealed interface UpdateState {
    data object Idle : UpdateState

    /** Test-Builds (eigene Kennung, anderer Schlüssel) aktualisieren sich nicht selbst. */
    data object Unsupported : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState

    /** Es gibt eine neuere Version, sie ist aber noch nicht geladen. */
    data class Available(val release: AppRelease) : UpdateState
    data class Downloading(val version: SemVer, val percent: Int) : UpdateState

    /** Die APK liegt geprüft bereit; es fehlt nur noch das Ja des Nutzers. */
    data class Ready(val version: SemVer, val notes: String) : UpdateState

    /**
     * Dem System übergeben. Es installiert – oder es will den Nutzer selbst noch fragen
     * ([awaitingUser]) und wartet auf dessen Antwort.
     */
    data class Installing(val version: SemVer, val awaitingUser: Boolean = false) : UpdateState

    /** Suche, Download oder Prüfung sind gescheitert. Was aus einer Installation wurde, steht in [InstallReport]. */
    data class Failed(val reason: Reason) : UpdateState {
        enum class Reason { CHECK, DOWNLOAD, VERIFY }
    }
}

/**
 * Ausgang der letzten Installation: Erfolg oder Fehler samt Status und Meldung des Systems. Er bleibt
 * stehen (auch über einen Neustart der App hinweg), bis der Nutzer ihn gesehen und geschlossen hat.
 */
data class InstallReport(val version: SemVer, val status: Int, val message: String) {
    val outcome: InstallOutcome? get() = InstallOutcome.of(status)
    val success: Boolean get() = status == InstallOutcome.SUCCESS.code
}

/** Rückfrage des Systems zur Installation; [shown] sagt, ob sie schon einmal geöffnet wurde. */
data class InstallConfirmation(val intent: Intent, val shown: Boolean)

/**
 * Selbst-Updater: sucht neue Versionen, lädt die APK in den Cache, prüft sie und übergibt sie auf
 * Wunsch dem System zur Installation. Installiert wird nie ohne ausdrückliches Ja des Nutzers.
 *
 * Geprüft wird in zwei Stufen. Die SHA-256-Prüfsumme aus dem Release schützt vor beschädigten
 * Downloads. Der eigentliche Schutz ist das Signaturzertifikat: Die neue APK muss mit demselben
 * Schlüssel signiert sein wie die installierte App – das prüft die App vorab und das System beim
 * Installieren noch einmal.
 *
 * Jede Installation wird mit Version und Sitzung notiert, bevor sie dem System übergeben wird, und
 * jede Rückmeldung des Systems dazu. So lässt sich auch nach einem Neustart sagen, was aus ihr wurde –
 * das System beendet die App, wenn es sie ersetzt, und ebenso, wenn „Unbekannte Apps installieren“
 * umgeschaltet wird.
 */
class AppUpdater(private val context: Context, private val source: UpdateSource) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val directory = File(context.cacheDir, "update")
    private val mutex = Mutex()

    /** Installierte Version; `null`, wenn der Versionsname kein SemVer ist. */
    val installed: SemVer? = SemVer.parse(AppContainer.versionName(context))

    /** Nur die signierte Release-App aktualisiert sich selbst. */
    val supported: Boolean =
        installed != null && (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0

    // Reihenfolge beachten: restore() weiter unten belegt diese Felder schon.
    private var latest: AppRelease? = null
    private var sessionId = prefs.getInt(KEY_INSTALL_SESSION, NO_SESSION)
    private val mutableReport = MutableStateFlow<InstallReport?>(null)
    private val mutableAttempt = MutableStateFlow<InstallAttempt?>(null)
    private val mutableConfirmation = MutableStateFlow<InstallConfirmation?>(null)

    /** Ausgang der letzten Installation, solange der Nutzer ihn nicht geschlossen hat. */
    val report: StateFlow<InstallReport?> = mutableReport.asStateFlow()

    /** Die zuletzt begonnene Installation mit ihrem letzten Status (für die Einstellungen und den Support). */
    val lastAttempt: StateFlow<InstallAttempt?> = mutableAttempt.asStateFlow()

    /** Offene Rückfrage des Systems; die Oberfläche öffnet sie, sobald sie sichtbar ist. */
    val confirmation: StateFlow<InstallConfirmation?> = mutableConfirmation.asStateFlow()

    /** Ist die Oberfläche der App gerade zu sehen? Sonst meldet sich eine Rückfrage als Benachrichtigung. */
    @Volatile
    var uiVisible = false

    private val mutableLog = MutableStateFlow(readLog())

    /** Was über die letzte Suche bekannt ist (für die Regeln in [AutoUpdate] und die Zeile unter „App-Update“). */
    val log: StateFlow<UpdateLog> = mutableLog.asStateFlow()

    private val mutableState = MutableStateFlow(restore())
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private fun readLog(): UpdateLog {
        val success = prefs.getLong(KEY_LAST_CHECK, 0L)
        return UpdateLog(
            // Versionen bis 0.6.0 haben nur die gelungene Suche notiert.
            attemptMs = prefs.getLong(KEY_LAST_ATTEMPT, success),
            successMs = success,
            found = prefs.getString(KEY_FOUND_VERSION, null)?.let(SemVer::parse),
            fault = UpdateFault.entries.firstOrNull { it.name == prefs.getString(KEY_FAULT, null) },
            faultMs = prefs.getLong(KEY_FAULT_MS, 0L),
        )
    }

    private fun note(log: UpdateLog) {
        prefs.edit {
            putLong(KEY_LAST_ATTEMPT, log.attemptMs)
            putLong(KEY_LAST_CHECK, log.successMs)
            putString(KEY_FOUND_VERSION, log.found?.toString())
            putString(KEY_FAULT, log.fault?.name)
            putLong(KEY_FAULT_MS, log.faultMs)
        }
        mutableLog.value = log
    }

    private fun noteFault(fault: UpdateFault) = note(log.value.copy(fault = fault, faultMs = System.currentTimeMillis()))

    private fun faultOf(error: IOException): UpdateFault {
        Log.w(TAG, "Update: ${error.javaClass.simpleName}: ${error.message}")
        return UpdateFault.of(error, (error as? HttpStatusException)?.code)
    }

    /** Ist eine neuere Version bekannt, die noch nicht bereitliegt (siehe [AutoUpdate.pending])? */
    fun pending(): Boolean {
        val current = installed ?: return false
        if (!supported || state.value is UpdateState.Installing) return false
        return AutoUpdate.pending(log.value, current, (state.value as? UpdateState.Ready)?.version, System.currentTimeMillis())
    }

    private fun apkFile(version: SemVer) = File(directory, "24h-ki-podcast-$version.apk")

    /**
     * Stellt nach einem Neustart den Stand wieder her: Was wurde aus einer begonnenen Installation,
     * liegt eine Version bereit? Räumt alte Dateien und liegengebliebene Sitzungen weg.
     */
    private fun restore(): UpdateState {
        val current = installed
        if (!supported || current == null) return UpdateState.Unsupported
        var attempt = readAttempt()
        if (attempt == null) {
            // Versionen bis 0.2.0 haben keine Installation notiert. Ist genau die Version installiert,
            // die bereitlag, dann war das Update erfolgreich.
            val prepared = prefs.getString(KEY_READY_VERSION, null)?.let(SemVer::parse)
            if (prepared == current) {
                prefs.edit(commit = true) {
                    putString(KEY_INSTALL_VERSION, current.toString())
                    putLong(KEY_INSTALL_STARTED, 0L)
                    putBoolean(KEY_INSTALL_SEEN, false)
                }
                attempt = readAttempt()
            }
        }
        val installer = context.packageManager.packageInstaller
        val sessions = runCatching { installer.mySessions }.getOrDefault(emptyList())
        val active = attempt != null && sessions.any { it.sessionId == sessionId && it.isCommitted }
        // Reste verwerfen – aber nie die abgeschickte Sitzung einer Installation, die noch läuft.
        for (session in sessions) {
            if (active && session.sessionId == sessionId) continue
            runCatching { installer.abandonSession(session.sessionId) }
        }
        val verdict = InstallStatus.verdict(attempt, current, active)
        Log.i(TAG, "Start: installiert $current, letzte Installation $attempt, Sitzung $sessionId aktiv=$active -> $verdict")
        when (verdict) {
            InstallVerdict.NONE -> Unit
            InstallVerdict.RUNNING -> if (attempt != null) {
                mutableAttempt.value = attempt
                // Die Rückfrage selbst lässt sich nach einem Neustart nicht wieder öffnen; die Karte
                // bietet dann „Abbrechen“ an, danach geht es mit „Installieren“ neu los.
                return UpdateState.Installing(
                    attempt.version,
                    awaitingUser = attempt.status == InstallOutcome.PENDING_USER_ACTION.code,
                )
            }
            InstallVerdict.INSTALLED -> {
                if (attempt?.status != InstallOutcome.SUCCESS.code) {
                    // Die Erfolgsmeldung des Systems fehlt oft, weil es die App beim Ersetzen beendet.
                    recordStatus(InstallOutcome.SUCCESS.code, "")
                    prefs.edit(commit = true) { putBoolean(KEY_INSTALL_SEEN, false) }
                }
                clearReady()
            }
            InstallVerdict.NO_RESULT -> recordStatus(InstallOutcome.NO_RESULT.code, "")
            InstallVerdict.FAILED -> Unit
        }
        attempt = readAttempt()
        mutableAttempt.value = attempt
        val status = attempt?.status
        if (attempt != null && status != null && !prefs.getBoolean(KEY_INSTALL_SEEN, false)) {
            mutableReport.value = InstallReport(attempt.version, status, attempt.message)
        }
        if (status != null && InstallStatus.discardsDownload(status)) clearReady()
        val ready = readyVersion()
        deleteAllExcept(ready)
        return if (ready != null) UpdateState.Ready(ready, prefs.getString(KEY_READY_NOTES, "").orEmpty()) else UpdateState.Idle
    }

    private fun readAttempt(): InstallAttempt? {
        val version = prefs.getString(KEY_INSTALL_VERSION, null)?.let(SemVer::parse) ?: return null
        return InstallAttempt(
            version = version,
            startedMs = prefs.getLong(KEY_INSTALL_STARTED, 0L),
            status = if (prefs.contains(KEY_INSTALL_STATUS)) prefs.getInt(KEY_INSTALL_STATUS, 0) else null,
            message = prefs.getString(KEY_INSTALL_MESSAGE, "").orEmpty(),
        )
    }

    /**
     * Notiert den Beginn einer Installation. Sofort auf die Platte (`commit`): Gleich danach kann das
     * System die App beenden, um sie zu ersetzen.
     */
    private fun beginAttempt(version: SemVer, session: Int) {
        sessionId = session
        prefs.edit(commit = true) {
            putString(KEY_INSTALL_VERSION, version.toString())
            putLong(KEY_INSTALL_STARTED, System.currentTimeMillis())
            putInt(KEY_INSTALL_SESSION, session)
            remove(KEY_INSTALL_STATUS)
            remove(KEY_INSTALL_MESSAGE)
            putBoolean(KEY_INSTALL_SEEN, false)
        }
        mutableAttempt.value = readAttempt()
        mutableReport.value = null
        mutableConfirmation.value = null
    }

    private fun recordStatus(status: Int, message: String) {
        prefs.edit(commit = true) {
            putInt(KEY_INSTALL_STATUS, status)
            putString(KEY_INSTALL_MESSAGE, message)
        }
        mutableAttempt.value = readAttempt()
    }

    /** Der Nutzer hat den Ausgang der letzten Installation gesehen und geschlossen. */
    fun acknowledgeReport() {
        prefs.edit { putBoolean(KEY_INSTALL_SEEN, true) }
        mutableReport.value = null
    }

    /** Version der bereitliegenden APK – nur, wenn sie neuer als die installierte ist und die Datei existiert. */
    private fun readyVersion(): SemVer? {
        val current = installed ?: return null
        val version = prefs.getString(KEY_READY_VERSION, null)?.let(SemVer::parse) ?: return null
        if (version <= current || !apkFile(version).isFile) {
            clearReady()
            return null
        }
        return version
    }

    private fun clearReady() = prefs.edit {
        remove(KEY_READY_VERSION)
        remove(KEY_READY_NOTES)
        remove(KEY_READY_SHA256)
    }

    private fun deleteAllExcept(keep: SemVer?) {
        val keepName = keep?.let { apkFile(it).name }
        directory.listFiles()?.forEach { if (it.name != keepName) it.delete() }
    }

    /**
     * Fragt nach neuen Versionen. Danach ist der Zustand „aktuell“, „verfügbar“ oder – wenn die
     * APK schon geprüft im Cache liegt – „bereit“.
     */
    suspend fun check(): UpdateState = mutex.withLock {
        val current = installed
        if (!supported || current == null) return@withLock UpdateState.Unsupported
        val before = mutableState.value
        if (before is UpdateState.Installing) return@withLock before
        if (before !is UpdateState.Ready) mutableState.value = UpdateState.Checking
        val releases = try {
            source.releases(newerThan = current)
        } catch (e: IOException) {
            val now = System.currentTimeMillis()
            note(log.value.copy(attemptMs = now, fault = faultOf(e), faultMs = now))
            // Eine bereitliegende Version bleibt trotz fehlgeschlagener Suche bereit.
            return@withLock publish(if (before is UpdateState.Ready) before else UpdateState.Failed(UpdateState.Failed.Reason.CHECK))
        }
        val now = System.currentTimeMillis()
        val newest = AppUpdate.newest(releases, current)
        latest = newest
        val known = log.value
        // Dass genau diese Version schon verworfen wurde, bleibt gemerkt; jeder andere Fehler ist mit der Suche erledigt.
        val rejected = known.fault == UpdateFault.REJECTED && known.found == newest?.version
        note(
            UpdateLog(
                attemptMs = now,
                successMs = now,
                found = newest?.version,
                fault = if (rejected) UpdateFault.REJECTED else null,
                faultMs = if (rejected) known.faultMs else 0L,
            ),
        )
        val ready = readyVersion()
        publish(
            when {
                newest == null -> {
                    deleteAllExcept(null)
                    UpdateState.UpToDate
                }
                // Auch eine neuere bereitliegende bleibt: GitHub nennt die ältere, solange ein Release noch entsteht.
                ready != null && ready >= newest.version -> UpdateState.Ready(ready, prefs.getString(KEY_READY_NOTES, "").orEmpty())
                else -> {
                    // Eine ältere bereitliegende Version ist überholt.
                    clearReady()
                    deleteAllExcept(null)
                    UpdateState.Available(newest)
                }
            },
        )
    }

    /** Lädt die neueste Version, prüft sie und legt sie bereit. Sucht vorher selbst, falls nötig. */
    suspend fun download(): UpdateState {
        if (latest == null) check()
        return mutex.withLock {
            val release = latest ?: return@withLock mutableState.value
            val current = mutableState.value
            if (current is UpdateState.Ready || current is UpdateState.Installing) return@withLock current
            val target = apkFile(release.version)
            publish(UpdateState.Downloading(release.version, 0))
            val checksum = try {
                val text = source.checksum(release)
                var shown = 0
                source.download(release, target) { loaded, total ->
                    val size = if (total > 0) total else release.apkSize
                    val percent = (loaded * 100 / size).toInt().coerceIn(0, 100)
                    if (percent != shown) {
                        shown = percent
                        mutableState.value = UpdateState.Downloading(release.version, percent)
                    }
                }
                text
            } catch (e: IOException) {
                target.delete()
                noteFault(faultOf(e))
                return@withLock publish(UpdateState.Failed(UpdateState.Failed.Reason.DOWNLOAD))
            } catch (e: CancellationException) {
                // Auftrag abgebrochen oder ersetzt: nicht auf „lädt“ stehen bleiben.
                target.delete()
                publish(UpdateState.Available(release))
                throw e
            }
            // Die Prüfung dauert nur Augenblicke; sie läuft zu Ende, damit der Stand nicht auf „lädt“ stehen bleibt.
            val hash = withContext(NonCancellable + Dispatchers.IO) { verify(target, release.version, checksum) }
            if (hash == null) {
                // Prüfsumme oder Signatur passen nicht: Datei verwerfen, nie installieren.
                target.delete()
                noteFault(UpdateFault.REJECTED)
                return@withLock publish(UpdateState.Failed(UpdateState.Failed.Reason.VERIFY))
            }
            note(log.value.copy(fault = null, faultMs = 0L))
            prefs.edit {
                putString(KEY_READY_VERSION, release.version.toString())
                putString(KEY_READY_NOTES, release.notes)
                putString(KEY_READY_SHA256, hash)
            }
            deleteAllExcept(release.version)
            publish(UpdateState.Ready(release.version, release.notes))
        }
    }

    /** Gibt die SHA-256 der Datei zurück, wenn Prüfsumme, Paket und Signatur stimmen; sonst `null`. */
    private fun verify(file: File, version: SemVer, checksumFile: String): String? {
        val expected = AppUpdate.parseChecksum(checksumFile) ?: return null
        val actual = file.inputStream().use(AppUpdate::sha256)
        if (!MessageDigest.isEqual(expected.toByteArray(), actual.toByteArray())) return null
        return if (verifyPackage(file, version)) actual else null
    }

    /**
     * Passt die APK zur installierten App? Gleiche Paketkennung, die erwartete und eine höhere
     * Version, und dasselbe Signaturzertifikat.
     */
    private fun verifyPackage(file: File, version: SemVer): Boolean = runCatching {
        val manager = context.packageManager
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val archive = manager.getPackageArchiveInfo(file.path, flags) ?: return false
        val current = manager.getPackageInfo(context.packageName, flags)
        if (archive.packageName != context.packageName) return false
        if (SemVer.parse(archive.versionName.orEmpty()) != version) return false
        if (archive.longVersionCode <= current.longVersionCode) return false
        val offered = certificates(archive.signingInfo)
        offered.isNotEmpty() && offered == certificates(current.signingInfo)
    }.getOrDefault(false)

    /** SHA-256 der Zertifikate, mit denen ein Paket aktuell signiert ist. */
    private fun certificates(info: SigningInfo?): Set<String> {
        val signers = info?.apkContentsSigners ?: return emptySet()
        return signers.map { AppUpdate.sha256(it.toByteArray().inputStream()) }.toSet()
    }

    /**
     * Darf die App Pakete installieren („Unbekannte Apps installieren“ für diese App erlaubt)? Wird vor
     * jeder Installation neu gefragt: Manche Telefone nehmen die Erlaubnis nach kurzer Zeit wieder weg.
     */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Der Nutzer hat Ja gesagt, es fehlt aber noch die Freigabe im System. Das wird gemerkt, weil das
     * System die App beendet, sobald die Freigabe umgeschaltet wird – danach soll es von selbst weitergehen.
     */
    fun rememberConsent(stage: SettingsStage = SettingsStage.UNKNOWN_APPS) {
        prefs.edit(commit = true) {
            putLong(KEY_CONSENT_MS, System.currentTimeMillis())
            putString(KEY_CONSENT_STAGE, stage.name)
        }
        logPermission("Ja gemerkt, Systemeinstellung wird geöffnet: $stage")
    }

    /** Welche Systemeinstellung für das offene Ja zuletzt geöffnet wurde. */
    fun consentStage(): SettingsStage =
        SettingsStage.entries.firstOrNull { it.name == prefs.getString(KEY_CONSENT_STAGE, null) } ?: SettingsStage.UNKNOWN_APPS

    /** Schritt rund um die Erlaubnis „Unbekannte Apps installieren“ im Systemprotokoll (für den Support). */
    fun logPermission(message: String) {
        Log.i(TAG, "Erlaubnis: $message")
    }

    fun clearConsent() = prefs.edit {
        remove(KEY_CONSENT_MS)
        remove(KEY_CONSENT_STAGE)
    }

    /** Wartet ein Ja des Nutzers noch auf die Freigabe im System? */
    fun consentPending(): Boolean =
        InstallStatus.consentStillValid(prefs.getLong(KEY_CONSENT_MS, 0L), System.currentTimeMillis())

    /**
     * Übergibt die bereitliegende APK dem System (`PackageInstaller`, Sitzungs-API). Aufgerufen wird
     * das nur nach einem Ja des Nutzers. Danach meldet sich das System über [UpdateInstallReceiver]:
     * erst mit seiner eigenen Rückfrage, dann mit dem Ergebnis.
     */
    suspend fun install(): Boolean = mutex.withLock {
        val ready = mutableState.value as? UpdateState.Ready ?: return@withLock false
        val file = apkFile(ready.version)
        Log.i(TAG, "Installation von ${ready.version} angefordert")
        val error = withContext(Dispatchers.IO) {
            // Unmittelbar vor der Installation noch einmal prüfen, dass die Datei unverändert ist.
            val known = prefs.getString(KEY_READY_SHA256, null)
            val intact = known != null && file.isFile &&
                file.inputStream().use(AppUpdate::sha256) == known && verifyPackage(file, ready.version)
            if (!intact) return@withContext InstallOutcome.REJECTED to ""
            try {
                commit(file, ready.version)
                null
            } catch (e: Exception) {
                InstallOutcome.NOT_STARTED to "${e.javaClass.simpleName}: ${e.message.orEmpty()}"
            }
        }
        if (error == null) return@withLock true
        val (outcome, message) = error
        Log.w(TAG, "Installation von ${ready.version} nicht begonnen: ${InstallStatus.describe(outcome.code, message)}")
        // Auch dieser Ausgang wird notiert und gezeigt – ohne Sitzung, denn das System weiß nichts davon.
        beginAttempt(ready.version, NO_SESSION)
        finish(ready.version, outcome.code, message)
        if (outcome == InstallOutcome.REJECTED) publish(UpdateState.Failed(UpdateState.Failed.Reason.VERIFY))
        false
    }

    private fun commit(file: File, version: SemVer) {
        val installer = context.packageManager.packageInstaller
        // Frühere Sitzungen sind überholt. Ihre Abbruch-Meldungen tragen eine andere Sitzungsnummer
        // und werden deshalb nicht dieser Installation zugeschrieben.
        runCatching { installer.mySessions.forEach { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Das System fragt immer selbst nach („Möchtest du diese App aktualisieren?“). Das ist der
            // Weg, den jede Installation von Hand nimmt und den Schutzdienste wie Play Protect kennen;
            // das stille Update ohne Rückfrage (bis 0.2.0) hängt dagegen von Bedingungen ab, die sich
            // je nach Gerät unterscheiden, und scheitert dann ohne ein Fenster des Systems.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output, 256 * 1024) }
                    session.fsync(output)
                }
                val result = Intent(context, UpdateInstallReceiver::class.java).setAction(UpdateInstallReceiver.ACTION_STATUS)
                // Veränderlich, weil das System Status und Rückfrage-Intent einträgt; das Ziel ist fest (explizit).
                val pending = PendingIntent.getBroadcast(
                    context,
                    id,
                    result,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                // Erst notieren und den Stand zeigen, dann abschicken: Die Antwort des Systems kann
                // sofort kommen, und es kann die App gleich danach beenden.
                beginAttempt(version, id)
                mutableState.value = UpdateState.Installing(version)
                session.commit(pending.intentSender)
                Log.i(TAG, "Sitzung $id für Version $version abgeschickt")
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            mutableState.value = readyOrIdle(version)
            throw e
        }
    }

    /**
     * Das System will den Nutzer selbst fragen ([confirm] öffnet seinen Dialog). Gibt die Version
     * zurück, um die es geht – oder `null`, wenn die Meldung zu keiner laufenden Installation gehört.
     */
    fun onUserActionRequired(session: Int, confirm: Intent?): SemVer? {
        val version = versionOf(session) ?: return null
        if (confirm == null) {
            finish(version, InstallOutcome.NO_RESULT.code, "STATUS_PENDING_USER_ACTION ohne Rückfrage")
            return null
        }
        Log.i(TAG, "Sitzung $session: ${InstallStatus.label(InstallOutcome.PENDING_USER_ACTION.code)}")
        recordStatus(InstallOutcome.PENDING_USER_ACTION.code, "")
        mutableConfirmation.value = InstallConfirmation(confirm, shown = false)
        mutableState.value = UpdateState.Installing(version, awaitingUser = true)
        return version
    }

    /** Die Oberfläche hat die Rückfrage des Systems geöffnet. */
    fun confirmationShown() {
        mutableConfirmation.value = mutableConfirmation.value?.copy(shown = true)
    }

    /** Endgültige Rückmeldung des Systems zur Installation (siehe [UpdateInstallReceiver]). */
    fun onInstallResult(session: Int, status: Int, message: String?) {
        Log.i(TAG, "Sitzung $session: ${InstallStatus.describe(status, message)}")
        val version = versionOf(session) ?: return
        finish(version, status, message.orEmpty())
    }

    /** Version der laufenden Installation, wenn [session] deren Sitzung ist; sonst `null`. */
    private fun versionOf(session: Int): SemVer? {
        val version = readAttempt()?.version
        if (session == NO_SESSION || session != sessionId || version == null) {
            Log.i(TAG, "Meldung zu Sitzung $session gehört zu keiner laufenden Installation (aktuell: $sessionId)")
            return null
        }
        return version
    }

    /** Hält den Ausgang fest, zeigt ihn an und stellt den Stand danach ein. */
    private fun finish(version: SemVer, status: Int, message: String) {
        recordStatus(status, message)
        prefs.edit(commit = true) { putBoolean(KEY_INSTALL_SEEN, false) }
        mutableConfirmation.value = null
        if (status == InstallOutcome.SUCCESS.code || InstallStatus.discardsDownload(status)) {
            clearReady()
            deleteAllExcept(null)
        }
        // Passt die Version nicht zum Gerät, hilft auch erneutes Laden nicht.
        if (status == InstallOutcome.INCOMPATIBLE.code) noteFault(UpdateFault.REJECTED)
        mutableReport.value = InstallReport(version, status, message)
        mutableState.value = readyOrIdle(version)
    }

    /** Ist die Oberfläche wieder sichtbar und die Sitzung verschwunden, ohne dass die App ersetzt wurde? */
    fun installStalled(): Boolean {
        if (mutableState.value !is UpdateState.Installing) return false
        return runCatching { context.packageManager.packageInstaller.getSessionInfo(sessionId) == null }.getOrDefault(true)
    }

    /**
     * Die Sitzung ist auch nach einer Wartezeit verschwunden, und das System hat nichts gemeldet:
     * Das ist ein Ergebnis („kein Ergebnis“), kein Grund zu schweigen. Die Version liegt weiter bereit.
     */
    fun settleStalled() {
        val installing = mutableState.value as? UpdateState.Installing ?: return
        if (!installStalled()) return
        Log.w(TAG, "Sitzung $sessionId ist verschwunden, ohne dass das System ein Ergebnis gemeldet hat")
        finish(installing.version, InstallOutcome.NO_RESULT.code, "")
    }

    /**
     * Bricht eine Installation ab, die hängt oder auf den Nutzer wartet. Hat das System schon mit dem
     * Ersetzen begonnen, übergeht es den Abbruch; die App meldet den Erfolg dann beim nächsten Start.
     */
    fun cancelInstall() {
        val installing = mutableState.value as? UpdateState.Installing ?: return
        val id = sessionId
        Log.i(TAG, "Installation von ${installing.version} abgebrochen (Sitzung $id)")
        finish(installing.version, InstallOutcome.ABORTED.code, "")
        acknowledgeReport()
        // Die Abbruch-Meldung des Systems zu dieser Sitzung soll nicht noch einmal als Ergebnis erscheinen.
        sessionId = NO_SESSION
        prefs.edit { putInt(KEY_INSTALL_SESSION, NO_SESSION) }
        runCatching { context.packageManager.packageInstaller.abandonSession(id) }
    }

    private fun readyOrIdle(version: SemVer?): UpdateState {
        val ready = readyVersion()
        return if (ready != null && (version == null || ready == version)) {
            UpdateState.Ready(ready, prefs.getString(KEY_READY_NOTES, "").orEmpty())
        } else {
            UpdateState.Idle
        }
    }

    /** Wurde für diese Version schon eine Benachrichtigung gezeigt? Jede Version meldet sich nur einmal. */
    fun shouldNotify(version: SemVer): Boolean = prefs.getString(KEY_NOTIFIED, null) != version.toString()

    fun markNotified(version: SemVer) = prefs.edit { putString(KEY_NOTIFIED, version.toString()) }

    private fun publish(state: UpdateState): UpdateState {
        mutableState.value = state
        return state
    }

    private companion object {
        /** Unter diesem Namen steht jede Rückmeldung des Systems im Protokoll (`adb logcat -s KiPodcastUpdate`). */
        const val TAG = "KiPodcastUpdate"
        const val NO_SESSION = -1
        const val KEY_LAST_CHECK = "lastCheckMs"
        const val KEY_LAST_ATTEMPT = "lastAttemptMs"
        const val KEY_FOUND_VERSION = "foundVersion"
        const val KEY_FAULT = "fault"
        const val KEY_FAULT_MS = "faultMs"
        const val KEY_READY_VERSION = "readyVersion"
        const val KEY_READY_NOTES = "readyNotes"
        const val KEY_READY_SHA256 = "readySha256"
        const val KEY_NOTIFIED = "notifiedVersion"
        const val KEY_INSTALL_VERSION = "installVersion"
        const val KEY_INSTALL_STARTED = "installStartedMs"
        const val KEY_INSTALL_SESSION = "installSession"
        const val KEY_INSTALL_STATUS = "installStatus"
        const val KEY_INSTALL_MESSAGE = "installMessage"
        const val KEY_INSTALL_SEEN = "installSeen"
        const val KEY_CONSENT_MS = "installConsentMs"
        const val KEY_CONSENT_STAGE = "installConsentStage"
    }
}
