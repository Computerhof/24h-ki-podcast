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
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.WishSync
import java.util.concurrent.TimeUnit

/**
 * Gleicht die Themenwünsche mit dem Briefkasten ab, sobald eine Verbindung besteht. Bei einer Störung folgen
 * weitere Versuche mit wachsendem Abstand, nach [MAX_ATTEMPTS] ist Schluss; ein untauglicher Schlüssel beendet
 * die Arbeit sofort.
 */
class WishWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val last = runAttemptCount >= MAX_ATTEMPTS - 1
        val outcome = applicationContext.appContainer.wishes.sync(lastAttempt = last)
        return if (outcome == WishSync.Outcome.RETRY && !last) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "wish-sync"
        private const val MAX_ATTEMPTS = 5

        /** [userRequest]: gerade getippt, also sofort und nicht erst nach der Wartezeit eines früheren Versuchs. */
        fun enqueue(context: Context, userRequest: Boolean) {
            val request = OneTimeWorkRequestBuilder<WishWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            val policy = if (userRequest) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, policy, request)
        }
    }
}
