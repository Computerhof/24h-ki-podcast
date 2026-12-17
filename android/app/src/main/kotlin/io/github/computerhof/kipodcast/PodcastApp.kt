package io.github.computerhof.kipodcast

import android.app.Application
import android.content.Context
import io.github.computerhof.kipodcast.data.EpisodeDownloads
import io.github.computerhof.kipodcast.data.FileEpisodeDownloads
import io.github.computerhof.kipodcast.data.HttpPodcastSource
import io.github.computerhof.kipodcast.data.PodcastRepository
import io.github.computerhof.kipodcast.data.PodcastSource
import io.github.computerhof.kipodcast.data.PrefsProgressStore
import io.github.computerhof.kipodcast.data.PrefsSettingsStore
import io.github.computerhof.kipodcast.data.ProgressStore
import io.github.computerhof.kipodcast.data.SettingsStore
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.playback.SleepTimer
import io.github.computerhof.kipodcast.work.SyncWorker
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

class PodcastApp : Application() {
    /** Die Bausteine der App; jeder sitzt hinter einer Schnittstelle und ist hier austauschbar verdrahtet. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannel(this)
        SyncWorker.schedule(this)
    }
}

class AppContainer(context: Context) {
    val settings: SettingsStore = PrefsSettingsStore(context)
    val progress: ProgressStore = PrefsProgressStore(context)
    val source: PodcastSource = HttpPodcastSource(userAgent = "24h-KI-Podcast-Android/" + versionName(context))
    val repository = PodcastRepository(source, File(context.filesDir, "cache"), settings)
    val downloads: EpisodeDownloads = FileEpisodeDownloads(File(context.filesDir, DOWNLOAD_DIRECTORY), source)

    /** Der Schlaf-Timer gehört zur Wiedergabe; Oberfläche und Dienst teilen sich diesen Zustand. */
    val sleepTimer = MutableStateFlow<SleepTimer>(SleepTimer.Off)

    companion object {
        /** Ordner der heruntergeladenen Folgen; er ist von der Datensicherung ausgenommen (siehe res/xml). */
        const val DOWNLOAD_DIRECTORY = "episodes"

        fun versionName(context: Context): String =
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                .getOrNull().orEmpty()
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as PodcastApp).container
