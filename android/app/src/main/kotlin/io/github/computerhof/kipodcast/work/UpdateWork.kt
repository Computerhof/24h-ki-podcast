package io.github.computerhof.kipodcast.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.AppUpdate
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.update.UpdateState
import java.util.concurrent.TimeUnit

/** Suche nach einer neuen App-Version; stößt bei Bedarf das Vorladen im WLAN an. */
object UpdateCheck {
    /**
     * @param intervalMs frühestens so lange nach der letzten Suche wieder fragen; 0 = sofort (Knopf).
     */
    suspend fun run(context: Context, container: AppContainer, intervalMs: Long): UpdateState {
        val updater = container.updater
        if (!updater.supported) return updater.state.value
        if (!AppUpdate.shouldCheck(System.currentTimeMillis(), updater.lastCheckMs, intervalMs)) {
            return updater.state.value
        }
        val state = updater.check()
        if (state is UpdateState.Available && container.settings.settings.value.autoUpdate) {
            UpdateDownloadWorker.enqueue(context, wifiOnly = true)
        }
        return state
    }
}

/**
 * Lädt die neue APK in den Cache, prüft sie und meldet „Update bereit“. Automatisch läuft das nur
 * in einem ungetakteten Netz (WLAN); „Jetzt laden“ in den Einstellungen nimmt jede Verbindung.
 */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val updater = applicationContext.appContainer.updater
        return when (val state = updater.download()) {
            is UpdateState.Ready -> {
                if (updater.shouldNotify(state.version)) {
                    Notifications.showUpdateReady(applicationContext, state.version.toString(), state.notes)
                    updater.markNotified(state.version)
                }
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

        fun enqueue(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresStorageNotLow(true)
                .build()
            val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
                .setConstraints(constraints)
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
