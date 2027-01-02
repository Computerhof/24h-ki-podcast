package io.github.computerhof.kipodcast.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.AutoUpdate
import io.github.computerhof.kipodcast.core.SyncRules
import io.github.computerhof.kipodcast.core.UpdateTrigger
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * Stündlicher Hintergrundlauf (nur Polling, kein Push-Dienst). Ob er wirklich abfragt, entscheidet
 * [SyncRules.shouldCheck]: morgens zwischen 05:00 und 09:59 Uhr (Europe/Berlin) jedes Mal,
 * sonst nur alle sechs Stunden. Derselbe Lauf sieht alle paar Stunden nach einer neuen App-Version
 * ([AutoUpdate.BACKGROUND_INTERVAL_MS]) und lädt sie im WLAN gleich mit.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val result = syncEpisodes(container)
        // Erst die Folgen, dann das Update: Bricht der Download ab, sind die Folgen schon abgeglichen.
        runCatching { UpdateCheck.run(applicationContext, container, UpdateTrigger.BACKGROUND) }
            .onFailure { if (it is CancellationException) throw it }
        return result
    }

    private suspend fun syncEpisodes(container: AppContainer): Result {
        if (!SyncRules.shouldCheck(System.currentTimeMillis(), container.settings.lastCheckMs)) {
            return Result.success()
        }
        return try {
            EpisodeSync(applicationContext, container).run(notify = true)
            Result.success()
        } catch (e: IOException) {
            // Kein Netz o. Ä.: kurz darauf noch einmal, sonst beim nächsten stündlichen Lauf.
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    companion object {
        private const val UNIQUE_NAME = "episode-sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
