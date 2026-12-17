package io.github.computerhof.kipodcast

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import io.github.computerhof.kipodcast.data.EpisodeDownloads
import io.github.computerhof.kipodcast.data.FileEpisodeDownloads
import io.github.computerhof.kipodcast.data.Http
import io.github.computerhof.kipodcast.data.HttpPodcastSource
import io.github.computerhof.kipodcast.data.PodcastRepository
import io.github.computerhof.kipodcast.data.PodcastSource
import io.github.computerhof.kipodcast.data.PrefsProgressStore
import io.github.computerhof.kipodcast.data.PrefsSettingsStore
import io.github.computerhof.kipodcast.data.ProgressStore
import io.github.computerhof.kipodcast.data.SettingsStore
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.playback.SleepTimer
import io.github.computerhof.kipodcast.ui.AppLanguage
import io.github.computerhof.kipodcast.update.AppUpdater
import io.github.computerhof.kipodcast.update.GitHubUpdateSource
import io.github.computerhof.kipodcast.update.UpdateSource
import io.github.computerhof.kipodcast.work.SyncWorker
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow

class PodcastApp : Application() {
    /** Die Bausteine der App; jeder sitzt hinter einer Schnittstelle und ist hier austauschbar verdrahtet. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        AppLanguage.applyDefault(this, container.settings)
        Notifications.ensureChannels(this)
        SyncWorker.schedule(this)
    }

    /** Nach einem Wechsel der Sprache tragen die Benachrichtigungs-Kanäle wieder die passenden Namen. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Notifications.ensureChannels(this)
    }
}

class AppContainer(context: Context) {
    val settings: SettingsStore = PrefsSettingsStore(context)
    val progress: ProgressStore = PrefsProgressStore(context)
    private val http = Http(userAgent = "24h-KI-Podcast-Android/" + versionName(context))
    val source: PodcastSource = HttpPodcastSource(http)
    val repository = PodcastRepository(source, File(context.filesDir, "cache"), settings)
    val downloads: EpisodeDownloads = FileEpisodeDownloads(File(context.filesDir, DOWNLOAD_DIRECTORY), source)

    /** Quelle neuer App-Versionen und der Selbst-Updater, der sie lädt, prüft und zur Installation anbietet. */
    val updateSource: UpdateSource = GitHubUpdateSource(http)
    val updater = AppUpdater(context.applicationContext, updateSource)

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
