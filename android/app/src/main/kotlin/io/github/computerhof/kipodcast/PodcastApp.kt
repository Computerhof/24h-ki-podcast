package io.github.computerhof.kipodcast

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import io.github.computerhof.kipodcast.core.GitHubWishMailbox
import io.github.computerhof.kipodcast.core.RemoteCommand
import io.github.computerhof.kipodcast.core.RemoteCommandJournal
import io.github.computerhof.kipodcast.data.EncryptedAccessKeyStore
import io.github.computerhof.kipodcast.data.EpisodeDownloads
import io.github.computerhof.kipodcast.data.FileEpisodeDownloads
import io.github.computerhof.kipodcast.data.FileWishStore
import io.github.computerhof.kipodcast.data.Http
import io.github.computerhof.kipodcast.data.HttpPodcastSource
import io.github.computerhof.kipodcast.data.KeystoreSecretBox
import io.github.computerhof.kipodcast.data.PodcastRepository
import io.github.computerhof.kipodcast.data.PodcastSource
import io.github.computerhof.kipodcast.data.PrefsProgressStore
import io.github.computerhof.kipodcast.data.PrefsSettingsStore
import io.github.computerhof.kipodcast.data.ProgressStore
import io.github.computerhof.kipodcast.data.SettingsStore
import io.github.computerhof.kipodcast.data.WishRepository
import io.github.computerhof.kipodcast.data.wishEndpoint
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.playback.NowPlaying
import io.github.computerhof.kipodcast.playback.SleepTimer
import io.github.computerhof.kipodcast.ui.AppLanguage
import io.github.computerhof.kipodcast.ui.AppShortcuts
import io.github.computerhof.kipodcast.update.AppUpdater
import io.github.computerhof.kipodcast.update.GitHubUpdateSource
import io.github.computerhof.kipodcast.update.UpdateNetworks
import io.github.computerhof.kipodcast.update.UpdateSource
import io.github.computerhof.kipodcast.work.SyncWorker
import io.github.computerhof.kipodcast.work.WishWorker
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class PodcastApp : Application() {
    /** Die Bausteine der App; jeder sitzt hinter einer Schnittstelle und ist hier austauschbar verdrahtet. */
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        AppLanguage.applyDefault(this, container.settings)
        Notifications.ensureChannels(this)
        AppShortcuts.publish(this)
        SyncWorker.schedule(this)
    }

    /** Nach einem Wechsel der Sprache tragen Benachrichtigungs-Kanäle und Kurzbefehle wieder die passenden Namen. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Notifications.ensureChannels(this)
        AppShortcuts.publish(this)
    }
}

class AppContainer(context: Context) {
    val settings: SettingsStore = PrefsSettingsStore(context)
    val progress: ProgressStore = PrefsProgressStore(context)
    private val userAgent = "24h-KI-Podcast-Android/" + versionName(context)
    private val http = Http(userAgent)
    val source: PodcastSource = HttpPodcastSource(http)
    val repository = PodcastRepository(source, File(context.filesDir, "cache"), settings)
    val downloads: EpisodeDownloads = FileEpisodeDownloads(File(context.filesDir, DOWNLOAD_DIRECTORY), source)

    /** Quelle neuer App-Versionen und der Selbst-Updater, der sie lädt, prüft und zur Installation anbietet. */
    val updateSource: UpdateSource = GitHubUpdateSource(http)
    val updater = AppUpdater(context.applicationContext, updateSource)
    val updateNetworks = UpdateNetworks(context.applicationContext)

    /**
     * Themenwünsche („Mehr dazu“). Schlüssel und Wünsche liegen in `no_backup`: Das System nimmt diesen Ordner
     * weder in die Sicherung noch in die Übertragung auf ein neues Gerät auf (siehe auch res/xml).
     */
    val wishes: WishRepository by lazy {
        val directory = File(context.noBackupFilesDir, "wishes")
        WishRepository(
            mailbox = GitHubWishMailbox(userAgent, wishEndpoint(context)),
            keys = EncryptedAccessKeyStore(File(directory, "key"), KeystoreSecretBox()),
            store = FileWishStore(File(directory, "book.json")),
            schedule = { userRequest -> WishWorker.enqueue(context, userRequest) },
        )
    }

    /** Der Schlaf-Timer gehört zur Wiedergabe; Oberfläche und Dienst teilen sich diesen Zustand. */
    val sleepTimer = MutableStateFlow<SleepTimer>(SleepTimer.Off)

    /** Stand der Wiedergabe für Bedienelemente außerhalb der App; der Wiedergabedienst schreibt ihn. */
    val nowPlaying = MutableStateFlow(NowPlaying())

    private val remoteJournal = RemoteCommandJournal()

    /**
     * Die letzten Befehle der Mediensteuerung des Systems (Medienkarte, Sperrbildschirm, Kopfhörer,
     * Auto), der neueste zuerst. Nur im Speicher; die Einstellungen zeigen sie unter „Über die App“.
     */
    val remoteCommands = MutableStateFlow<List<RemoteCommand>>(emptyList())

    /** Nimmt einen Befehl von außen in [remoteCommands] auf (Aufruf auf dem Haupt-Thread). */
    fun noteRemoteCommand(command: RemoteCommand) {
        remoteCommands.value = remoteJournal.add(command)
    }

    /** Für Aufträge, die länger leben als ihr Auslöser (etwa der Tipper auf die Kachel). */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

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
