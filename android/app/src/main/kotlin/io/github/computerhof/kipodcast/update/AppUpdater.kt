package io.github.computerhof.kipodcast.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import androidx.core.content.edit
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.core.AppRelease
import io.github.computerhof.kipodcast.core.AppUpdate
import io.github.computerhof.kipodcast.core.SemVer
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    data class Installing(val version: SemVer) : UpdateState
    data class Failed(val reason: Reason, val detail: String = "") : UpdateState {
        enum class Reason { CHECK, DOWNLOAD, VERIFY, INSTALL }
    }
}

/**
 * Selbst-Updater: sucht neue Versionen, lädt die APK in den Cache, prüft sie und übergibt sie auf
 * Wunsch dem System zur Installation. Installiert wird nie ohne ausdrückliches Ja des Nutzers.
 *
 * Geprüft wird in zwei Stufen. Die SHA-256-Prüfsumme aus dem Release schützt vor beschädigten
 * Downloads. Der eigentliche Schutz ist das Signaturzertifikat: Die neue APK muss mit demselben
 * Schlüssel signiert sein wie die installierte App – das prüft die App vorab und das System beim
 * Installieren noch einmal.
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

    private val mutableState = MutableStateFlow(restore())
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private var latest: AppRelease? = null
    private var sessionId = -1

    /** Zeitpunkt der letzten erfolgreichen Suche (0 = nie). */
    var lastCheckMs: Long
        get() = prefs.getLong(KEY_LAST_CHECK, 0L)
        private set(value) = prefs.edit { putLong(KEY_LAST_CHECK, value) }

    private fun apkFile(version: SemVer) = File(directory, "24h-ki-podcast-$version.apk")

    /** Stellt nach einem Neustart den Zustand „bereit“ wieder her und räumt alte Dateien weg. */
    private fun restore(): UpdateState {
        if (!supported) return UpdateState.Unsupported
        runCatching {
            // Liegengebliebene Installationssitzungen dieser App verwerfen.
            val installer = context.packageManager.packageInstaller
            installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        }
        val ready = readyVersion()
        deleteAllExcept(ready)
        return if (ready != null) UpdateState.Ready(ready, prefs.getString(KEY_READY_NOTES, "").orEmpty()) else UpdateState.Idle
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
            // Eine bereitliegende Version bleibt trotz fehlgeschlagener Suche bereit.
            return@withLock publish(if (before is UpdateState.Ready) before else UpdateState.Failed(UpdateState.Failed.Reason.CHECK))
        }
        lastCheckMs = System.currentTimeMillis()
        val newest = AppUpdate.newest(releases, current)
        latest = newest
        val ready = readyVersion()
        publish(
            when {
                newest == null -> {
                    deleteAllExcept(null)
                    UpdateState.UpToDate
                }
                ready == newest.version -> UpdateState.Ready(ready, prefs.getString(KEY_READY_NOTES, "").orEmpty())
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
                return@withLock publish(UpdateState.Failed(UpdateState.Failed.Reason.DOWNLOAD))
            } catch (e: CancellationException) {
                // Auftrag abgebrochen oder ersetzt: nicht auf „lädt“ stehen bleiben.
                target.delete()
                publish(UpdateState.Available(release))
                throw e
            }
            val hash = withContext(Dispatchers.IO) { verify(target, release.version, checksum) }
            if (hash == null) {
                // Prüfsumme oder Signatur passen nicht: Datei verwerfen, nie installieren.
                target.delete()
                return@withLock publish(UpdateState.Failed(UpdateState.Failed.Reason.VERIFY))
            }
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

    /** Darf die App Pakete installieren („Unbekannte Apps installieren“ für diese App erlaubt)? */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Übergibt die bereitliegende APK dem System (`PackageInstaller`, Sitzungs-API). Aufgerufen wird
     * das nur nach einem Ja des Nutzers. Das System darf seine eigene Rückfrage auslassen, wenn es
     * die Bedingungen dafür erfüllt sieht; sonst zeigt es seinen Bestätigungsdialog.
     */
    suspend fun install(): Boolean = mutex.withLock {
        val ready = mutableState.value as? UpdateState.Ready ?: return@withLock false
        val file = apkFile(ready.version)
        val started = withContext(Dispatchers.IO) {
            // Unmittelbar vor der Installation noch einmal prüfen, dass die Datei unverändert ist.
            val known = prefs.getString(KEY_READY_SHA256, null)
            val intact = known != null && file.isFile &&
                file.inputStream().use(AppUpdate::sha256) == known && verifyPackage(file, ready.version)
            if (!intact) return@withContext null
            runCatching { commit(file) }.isSuccess
        }
        when (started) {
            null -> {
                file.delete()
                clearReady()
                publish(UpdateState.Failed(UpdateState.Failed.Reason.VERIFY))
                false
            }
            false -> {
                publish(UpdateState.Failed(UpdateState.Failed.Reason.INSTALL))
                false
            }
            else -> {
                publish(UpdateState.Installing(ready.version))
                true
            }
        }
    }

    private fun commit(file: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Der Nutzer hat in der App schon Ja gesagt; das System entscheidet, ob es zusätzlich fragt.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        sessionId = id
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
                session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    /** Rückmeldung des Systems zur Installation (siehe [UpdateInstallReceiver]). */
    fun onInstallResult(status: Int, message: String?) {
        val installing = mutableState.value as? UpdateState.Installing
        when (status) {
            // Meist beendet das System die App vorher; der neue Start räumt dann auf.
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> backToReady(installing?.version)
            else -> {
                if (status == PackageInstaller.STATUS_FAILURE_INVALID || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
                    clearReady()
                    deleteAllExcept(null)
                }
                mutableState.value = UpdateState.Failed(UpdateState.Failed.Reason.INSTALL, message.orEmpty())
            }
        }
    }

    /**
     * Die Oberfläche ist wieder sichtbar: Gibt es die Installationssitzung nicht mehr, ohne dass die
     * App ersetzt wurde, dann wurde abgebrochen – die Version liegt weiter bereit.
     */
    fun onResumed() {
        val installing = mutableState.value as? UpdateState.Installing ?: return
        val gone = runCatching { context.packageManager.packageInstaller.getSessionInfo(sessionId) == null }
            .getOrDefault(true)
        if (gone) backToReady(installing.version)
    }

    private fun backToReady(version: SemVer?) {
        val ready = readyVersion()
        mutableState.value = if (ready != null && (version == null || ready == version)) {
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
        const val KEY_LAST_CHECK = "lastCheckMs"
        const val KEY_READY_VERSION = "readyVersion"
        const val KEY_READY_NOTES = "readyNotes"
        const val KEY_READY_SHA256 = "readySha256"
        const val KEY_NOTIFIED = "notifiedVersion"
    }
}
