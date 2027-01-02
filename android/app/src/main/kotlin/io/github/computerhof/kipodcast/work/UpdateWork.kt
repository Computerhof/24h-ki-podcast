package io.github.computerhof.kipodcast.work

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.AutoUpdate
import io.github.computerhof.kipodcast.core.UpdateTrigger
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.update.UpdateState
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.combine

/** Sucht nach einer neuen App-Version und lädt sie im WLAN von selbst. */
object UpdateCheck {
    private const val TAG = "KiPodcastUpdate"

    /**
     * Sucht, wenn es an der Zeit ist, und sorgt dafür, dass eine gefundene Version geladen wird: im WLAN
     * gleich hier, sonst über einen Auftrag, der auf WLAN wartet. Gleich hier heißt: ohne Umweg über einen
     * weiteren Auftrag des Systems, den es bei einer gebremsten App lange liegen lassen kann.
     */
    suspend fun run(context: Context, container: AppContainer, trigger: UpdateTrigger) {
        val updater = container.updater
        if (!updater.supported) return
        val network = container.updateNetworks.current()
        if (AutoUpdate.shouldCheck(trigger, network, updater.log.value, updater.pending(), System.currentTimeMillis())) {
            updater.check()
            Log.i(TAG, "Suche ($trigger, Netz $network): ${updater.log.value}")
        }
        if (!container.settings.settings.value.autoUpdate || !updater.pending()) return
        // Der Auftrag bleibt auch dann stehen, wenn gleich hier geladen wird: Er springt ein, falls das
        // System die App dabei anhält oder das WLAN wegfällt. Liegt die Version schon bereit, tut er nichts.
        UpdateDownloadWorker.enqueue(context, wifiOnly = true)
        loadOnWifi(context, container)
    }

    /**
     * Lädt ohne Zutun, aber nur, solange die App über ein ungetaktetes WLAN geht und das automatische Laden
     * an ist. Ergebnis `null`, wenn das nicht (mehr) so ist.
     */
    suspend fun loadOnWifi(context: Context, container: AppContainer): UpdateState? {
        val networks = container.updateNetworks
        val settings = container.settings.settings
        if (!AutoUpdate.mayLoad(settings.value.autoUpdate, networks.current())) return null
        val allowed = networks.changes.combine(settings) { network, current -> AutoUpdate.mayLoad(current.autoUpdate, network) }
        val state = networks.whileAllowed(allowed) { container.updater.download() }
        val result = when (state) {
            null -> "abgebrochen, kein WLAN mehr oder abgeschaltet"
            is UpdateState.Ready -> "Version ${state.version} liegt bereit"
            is UpdateState.Failed -> "gescheitert (${state.reason})"
            else -> "nichts zu laden"
        }
        Log.i(TAG, "Automatisch laden: $result")
        if (state is UpdateState.Ready) announce(context, container, state)
        return state
    }

    /** Meldet „Update bereit“, je Version einmal. Ohne Erlaubnis für Benachrichtigungen gilt sie nicht als gemeldet. */
    fun announce(context: Context, container: AppContainer, ready: UpdateState.Ready) {
        val updater = container.updater
        if (!updater.shouldNotify(ready.version) || !Notifications.canPost(context)) return
        Notifications.showUpdateReady(context, ready.version.toString(), ready.notes)
        updater.markNotified(ready.version)
    }
}

/**
 * Lädt die neue APK in den Cache, prüft sie und meldet „Update bereit“. Automatisch läuft das nur
 * in einem ungetakteten WLAN; „Jetzt laden“ in den Einstellungen nimmt jede Verbindung.
 */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        // Aufträge aus Versionen bis 0.6.0 tragen die Angabe nicht; im Zweifel nur im WLAN.
        val state = if (inputData.getBoolean(KEY_WIFI_ONLY, true)) {
            if (!container.settings.settings.value.autoUpdate) return Result.success()
            // „Ungetaktet“ kann auch Mobilfunk mit unbegrenztem Tarif sein: dann weiter auf WLAN warten.
            UpdateCheck.loadOnWifi(applicationContext, container) ?: return Result.retry()
        } else {
            container.updater.download()
        }
        return when (state) {
            is UpdateState.Ready -> {
                UpdateCheck.announce(applicationContext, container, state)
                Result.success()
            }
            is UpdateState.Failed -> when {
                // Eine verworfene Datei (Prüfsumme/Signatur) wird nicht stur neu geladen.
                state.reason == UpdateState.Failed.Reason.VERIFY -> Result.failure()
                runAttemptCount < 3 -> Result.retry()
                else -> Result.failure()
            }
            else -> Result.success()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "update-download"
        private const val KEY_WIFI_ONLY = "wifiOnly"

        fun enqueue(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build()
            val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_WIFI_ONLY to wifiOnly))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            // Ein ausdrücklicher Wunsch ersetzt einen wartenden WLAN-Auftrag, nicht umgekehrt.
            val policy = if (wifiOnly) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, policy, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}
