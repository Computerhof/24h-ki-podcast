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
import androidx.work.workDataOf
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.SyncRules
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Lädt Folgen für die Wiedergabe ohne Netz und räumt danach alte Downloads auf.
 * Ohne Eingabedaten lädt er die neuesten ungehörten Folgen (automatisches Vorladen),
 * mit [KEY_IDS] genau die gewünschten Folgen (Knopf im Archiv).
 */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val episodes = container.repository.ensureLoaded()
        val keep = container.settings.settings.value.keepCount
        val requested = inputData.getStringArray(KEY_IDS)?.toSet()

        val targets = if (requested != null) {
            episodes.filter { it.id in requested }
        } else {
            SyncRules.downloadCandidates(episodes, container.progress::get, container.downloads.downloaded.value, keep)
        }

        var failed = false
        for (episode in targets) {
            try {
                container.downloads.download(episode)
            } catch (e: IOException) {
                failed = true
            }
        }
        // Zu jeder geladenen Folge gehören Shownotes und Skript, damit auch das Mitlesen offline geht.
        for (id in container.downloads.downloaded.value) {
            if (!container.repository.hasDetails(id)) container.repository.details(id)
        }
        cleanUp(container, protect = requested.orEmpty())

        return when {
            !failed -> Result.success()
            runAttemptCount < 3 -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        const val KEY_IDS = "ids"
        private const val AUTO_NAME = "download-auto"

        /** Löscht Downloads über der eingestellten Anzahl; die geladene Folge bleibt immer. */
        fun cleanUp(container: AppContainer, protect: Set<String> = emptySet()) {
            val keep = container.settings.settings.value.keepCount
            val protectedIds = protect + setOfNotNull(container.settings.lastPlayedEpisodeId)
            SyncRules.downloadsToDelete(container.downloads.list(), keep, protectedIds)
                .forEach(container.downloads::delete)
        }

        /** Automatisches Vorladen; wartet bei „Nur im WLAN“ auf ein ungetaktetes Netz. */
        fun enqueueAuto(context: Context, wifiOnly: Boolean, replace: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(constraints(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
                .build()
            val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(AUTO_NAME, policy, request)
        }

        /** Ausdrücklich gewünschter Download einer Folge: lädt mit jeder Verbindung. */
        fun enqueueManual(context: Context, episodeId: String) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(constraints(NetworkType.CONNECTED))
                .setInputData(workDataOf(KEY_IDS to arrayOf(episodeId)))
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("download-$episodeId", ExistingWorkPolicy.KEEP, request)
        }

        fun cancelAuto(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(AUTO_NAME)
        }

        private fun constraints(network: NetworkType) = Constraints.Builder()
            .setRequiredNetworkType(network)
            .setRequiresStorageNotLow(true)
            .build()
    }
}
