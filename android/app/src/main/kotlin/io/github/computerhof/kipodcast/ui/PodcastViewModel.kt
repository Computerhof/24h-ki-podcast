package io.github.computerhof.kipodcast.ui

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.Archive
import io.github.computerhof.kipodcast.core.ArchiveFilter
import io.github.computerhof.kipodcast.core.ChapterNavigation
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.EpisodeDetails
import io.github.computerhof.kipodcast.core.InstallAttempt
import io.github.computerhof.kipodcast.core.InstallPermission
import io.github.computerhof.kipodcast.core.MediaIds
import io.github.computerhof.kipodcast.core.PermissionStep
import io.github.computerhof.kipodcast.core.SettingsStage
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.Progress
import io.github.computerhof.kipodcast.core.SkipDirection
import io.github.computerhof.kipodcast.core.SkipTarget
import io.github.computerhof.kipodcast.core.TopicWish
import io.github.computerhof.kipodcast.core.Transcript
import io.github.computerhof.kipodcast.core.UpdateLog
import io.github.computerhof.kipodcast.core.UpdateNetwork
import io.github.computerhof.kipodcast.core.UpdateTrigger
import io.github.computerhof.kipodcast.core.WishBook
import io.github.computerhof.kipodcast.core.WishTap
import io.github.computerhof.kipodcast.data.KeyResult
import io.github.computerhof.kipodcast.data.KeyStatus
import io.github.computerhof.kipodcast.data.Settings
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.playback.PlaybackService
import io.github.computerhof.kipodcast.playback.SleepTimer
import io.github.computerhof.kipodcast.update.UpdateState
import io.github.computerhof.kipodcast.work.DownloadWorker
import io.github.computerhof.kipodcast.work.EpisodeSync
import io.github.computerhof.kipodcast.update.InstallConfirmation
import io.github.computerhof.kipodcast.update.InstallReport
import io.github.computerhof.kipodcast.update.AutoBlockerLink
import io.github.computerhof.kipodcast.update.AutoBlockerLinks
import io.github.computerhof.kipodcast.work.UpdateCheck
import io.github.computerhof.kipodcast.work.UpdateDownloadWorker
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** So lange hat die Meldung des Systems Zeit, nachdem eine Installationssitzung verschwunden ist. */
private const val STALLED_GRACE_MS = 4_000L

/** Zustand der Oberfläche. Die Wiedergabe selbst läuft im [PlaybackService]; hier wird sie nur gesteuert. */
class PodcastViewModel(application: Application) : AndroidViewModel(application) {
    private val app: Application get() = getApplication()
    private val container = application.appContainer
    private val repository = container.repository

    val episodes: StateFlow<List<Episode>> = repository.episodes
    val progress: StateFlow<Map<String, Progress>> = container.progress.all
    val settings: StateFlow<Settings> = container.settings.settings
    val downloaded: StateFlow<Set<String>> = container.downloads.downloaded
    val activeDownloads: StateFlow<Map<String, Float>> = container.downloads.active
    val searchIndex: StateFlow<Map<String, List<String>>?> = repository.searchIndex
    val sleepTimer: StateFlow<SleepTimer> = container.sleepTimer.asStateFlow()

    /** Was der Player gerade tut. [loadedId] ist die Folge im Player, nicht unbedingt die angezeigte. */
    data class PlayerState(
        val loadedId: String? = null,
        val isPlaying: Boolean = false,
        val isLoading: Boolean = false,
        val speed: Float = 1f,
    )

    private val playerState = MutableStateFlow(PlayerState(speed = settings.value.speed))
    val player: StateFlow<PlayerState> = playerState.asStateFlow()

    private val selected = MutableStateFlow<String?>(null)

    /** Die Folge, die der Player-Bildschirm zeigt. */
    val selectedId: StateFlow<String?> = selected.asStateFlow()

    sealed interface DetailsState {
        data object Loading : DetailsState
        data class Ready(val id: String, val details: EpisodeDetails, val document: Transcript.Document) : DetailsState
        data object Failed : DetailsState
    }

    private val detailsState = MutableStateFlow<DetailsState>(DetailsState.Loading)
    val details: StateFlow<DetailsState> = detailsState.asStateFlow()
    private var detailsJob: Job? = null

    enum class RefreshState { IDLE, LOADING, FAILED }

    private val refreshState = MutableStateFlow(RefreshState.IDLE)
    val refresh: StateFlow<RefreshState> = refreshState.asStateFlow()

    private val lastCheck = MutableStateFlow(container.settings.lastCheckMs)

    /** Zeitpunkt der letzten erfolgreichen Abfrage (0 = nie). */
    val lastCheckMs: StateFlow<Long> = lastCheck.asStateFlow()

    private val notificationPrompt = MutableStateFlow(!container.settings.notificationPromptHandled)

    /** Soll die Frage „Neue Folgen melden?“ noch gezeigt werden? */
    val showNotificationPrompt: StateFlow<Boolean> = notificationPrompt.asStateFlow()

    /** Kurze Hinweise für die Oberfläche (Text aus den Ressourcen samt Platzhaltern). */
    data class Message(@StringRes val text: Int, val args: List<Any> = emptyList())

    private val messageFlow = MutableSharedFlow<Message>(extraBufferCapacity = 8)
    val messages: SharedFlow<Message> = messageFlow.asSharedFlow()

    private val position = MutableStateFlow(0.0)

    /** Position der geladenen Folge in Sekunden; wird nur abgefragt, solange die Oberfläche zuhört. */
    val positionSeconds: StateFlow<Double> = position.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null

    /** Aufträge, die vor der Verbindung kamen; sie laufen danach in derselben Reihenfolge. */
    private val whenConnected = ArrayDeque<(MediaController) -> Unit>()

    // ---------- Verbindung zum Wiedergabedienst ----------

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = syncFromPlayer()

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            messageFlow.tryEmit(Message(R.string.playback_error))
        }
    }

    private val controllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            this@PodcastViewModel.controller = null
            controllerFuture = null
            playerState.update { it.copy(isPlaying = false, isLoading = false) }
        }
    }

    private fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).setListener(controllerListener).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val connected = runCatching { future.get() }.getOrNull()
                if (connected == null) {
                    controllerFuture = null
                    whenConnected.clear()
                    return@addListener
                }
                controller = connected
                connected.addListener(playerListener)
                syncFromPlayer()
                runWaiting(connected)
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    /**
     * Holt die Aufträge aus [whenConnected] nach, mit etwas Abstand: Fallen `play()` und ein Sprung in dieselbe
     * Millisekunde, meldet der Controller bis zur Antwort des Dienstes die Stelle vor dem Sprung (Media3 1.11.1,
     * `MediaUtils.getUpdatedCurrentPositionMs`), und der nächste Tipp auf ±30 s rechnet von dort.
     */
    private fun runWaiting(connected: MediaController) {
        viewModelScope.launch {
            while (controller === connected && whenConnected.isNotEmpty()) {
                whenConnected.removeFirst()(connected)
                delay(2)
            }
        }
    }

    /** Führt [action] mit dem verbundenen Player aus; verbindet vorher neu, falls nötig. */
    private fun withController(action: (MediaController) -> Unit) {
        val c = controller
        if (c != null) {
            action(c)
        } else {
            whenConnected.addLast(action)
            connect()
        }
    }

    private fun syncFromPlayer() {
        val c = controller ?: return
        val loaded = c.currentMediaItem?.mediaId?.let(MediaIds::episodeIdOf)
        val previous = playerState.value.loadedId
        playerState.value = PlayerState(
            loadedId = loaded,
            isPlaying = c.isPlaying,
            isLoading = c.playbackState == Player.STATE_BUFFERING && c.playWhenReady,
            speed = c.playbackParameters.speed,
        )
        if (loaded != null) position.value = c.currentPosition / 1000.0
        // Wechselt der Player die Folge (Auto, „Danach: nächste ungehörte“), zeigt die Oberfläche sie an.
        if (loaded != null && loaded != previous) select(loaded)
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
    }

    // ---------- Auswahl und Details ----------

    private fun selectInitial(list: List<Episode>) {
        select(playerState.value.loadedId ?: list.first().id)
    }

    private fun select(id: String) {
        if (selected.value == id && detailsState.value !is DetailsState.Failed) return
        selected.value = id
        loadDetails(id)
    }

    private fun loadDetails(id: String) {
        detailsJob?.cancel()
        detailsState.value = DetailsState.Loading
        detailsJob = viewModelScope.launch {
            val loaded = repository.details(id)
            detailsState.value = if (loaded != null) {
                DetailsState.Ready(id, loaded, Transcript.build(loaded))
            } else {
                DetailsState.Failed
            }
        }
    }

    fun retryDetails() {
        selected.value?.let(::loadDetails)
    }

    /** Folge anzeigen und auf Wunsch gleich abspielen (Archiv, Benachrichtigung, „Weiterhören“). */
    fun openEpisode(id: String, play: Boolean) {
        Notifications.cancelNewEpisode(app)
        select(id)
        if (!play) return
        if (playerState.value.loadedId == id) {
            withController { c -> if (!c.isPlaying) resume(c) }
        } else {
            load(id, null, play = true)
        }
    }

    /** Kurzbefehl „Neueste Folge“: zeigt und spielt die neueste Folge. */
    fun playLatest() {
        viewModelScope.launch {
            repository.ensureLoaded().firstOrNull()?.let { openEpisode(it.id, play = true) }
        }
    }

    fun setDynamicColors(enabled: Boolean) {
        container.settings.update { it.copy(dynamicColors = enabled) }
    }

    /** Sprachsuche: spielt die erste passende Folge; ohne Suchtext die zuletzt gehörte oder die neueste. */
    fun playFromSearch(query: String?) {
        viewModelScope.launch {
            val list = repository.ensureLoaded()
            if (list.isEmpty()) return@launch
            val hit = if (query.isNullOrBlank()) {
                null
            } else {
                Archive(list, searchIndex.value).filter(ArchiveFilter.ALL, query, container.progress::get).firstOrNull()
            }
            val id = hit?.id
                ?: selected.value
                ?: container.settings.lastPlayedEpisodeId?.takeIf { repository.episode(it) != null }
                ?: list.first().id
            openEpisode(id, play = true)
        }
    }

    // ---------- Wiedergabe ----------

    private fun episode(id: String?): Episode? = id?.let(repository::episode)

    /**
     * Liegt die Folge [id] im Player? Fragt den Player selbst: [playerState] folgt erst mit der nächsten
     * Nachricht des Haupt-Threads, also zu spät für Aufträge aus [whenConnected], die direkt aufeinander folgen.
     */
    private fun isLoaded(id: String?): Boolean {
        val c = controller ?: return id != null && playerState.value.loadedId == id
        return id != null && c.currentMediaItem?.mediaId?.let(MediaIds::episodeIdOf) == id
    }

    /** Lädt die Folge in den Player; ohne [startSeconds] ab der gemerkten Stelle. */
    private fun load(id: String, startSeconds: Double?, play: Boolean) {
        withController { c ->
            val item = MediaItem.Builder().setMediaId(MediaIds.episode(id)).build()
            val start = startSeconds ?: resumePosition(id).also { resume ->
                if (resume > 0) messageFlow.tryEmit(Message(R.string.resume_from, listOf(PlaybackRules.formatTime(resume))))
            }
            // Stelle und Index immer mitgeben: Bei `setMediaItem` meldet der Controller bis zur Antwort des
            // Dienstes die alte Position (meist 0), auch wenn eine Startstelle dabei ist (Media3 1.11.1).
            // Ein Tipp auf ±30 s in dieser Zeit würde dann von dort aus rechnen.
            c.setMediaItems(listOf(item), 0, (start * 1000).toLong())
            c.prepare()
            if (play) c.play()
        }
    }

    /**
     * Springt in der geladenen Folge an die Stelle [seconds]. Bewusst mit dem Index des Eintrags:
     * `seekTo(position)` verwirft Media3 ohne Fehler, solange der Anfang der Datei noch lädt
     * (`COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM` fehlt so lange) – der Sprung ginge verloren.
     */
    private fun seek(c: MediaController, seconds: Double) {
        c.seekTo(c.currentMediaItemIndex, (seconds * 1000).toLong())
        position.value = seconds
    }

    private fun resume(c: MediaController) {
        when (c.playbackState) {
            Player.STATE_ENDED -> c.seekTo(0)
            Player.STATE_IDLE -> c.prepare()
            else -> Unit
        }
        c.play()
    }

    fun togglePlay() {
        togglePlay(selected.value ?: return)
    }

    /** Wiedergabe/Pause der Folge [id] (der Mini-Player meint die geladene, nicht die angezeigte). */
    fun togglePlay(id: String) {
        if (!isLoaded(id)) {
            load(id, null, play = true)
            return
        }
        withController { c -> if (c.isPlaying) c.pause() else resume(c) }
    }

    /** Springt zur Stelle [seconds] der angezeigten Folge und spielt (Kapitel oder Satz angetippt). */
    fun playFrom(seconds: Double) {
        val id = selected.value ?: return
        if (!isLoaded(id)) {
            load(id, seconds, play = true)
            return
        }
        withController { c ->
            seek(c, seconds)
            if (!c.isPlaying) resume(c)
        }
    }

    /** Verschiebt die Stelle, ohne die Wiedergabe zu starten (Zeitleiste). */
    fun moveTo(seconds: Double) {
        moveTo(selected.value ?: return, seconds)
    }

    private fun moveTo(id: String, seconds: Double) {
        val duration = episode(id)?.duration ?: 0.0
        val target = if (duration > 0) seconds.coerceIn(0.0, duration) else seconds.coerceAtLeast(0.0)
        if (isLoaded(id)) {
            withController { c -> seek(c, target) }
        } else {
            // Noch nicht geladen: Folge an dieser Stelle in den Player legen, aber nicht starten.
            load(id, target, play = false)
        }
    }

    /**
     * ±30 s und −10 s: in der Folge [id] (der Mini-Player meint die geladene), sonst in der angezeigten.
     * Gerechnet wird erst mit verbundenem Player, damit auch mehrere Tipps kurz nach dem Start der App
     * jeder für sich zählen.
     */
    fun skip(deltaSeconds: Int, id: String? = null) = withController {
        val target = id ?: selected.value
        if (target != null) moveTo(target, positionOf(target) + deltaSeconds)
    }

    /** Kapitel vor oder zurück, wie im Hörbuch (siehe [ChapterNavigation]). */
    fun jumpChapter(direction: SkipDirection) {
        val id = selected.value ?: return
        if (isLoaded(id)) {
            // Die Folge läuft im Wiedergabedienst: Er springt, damit App, Benachrichtigung und
            // Kopfhörer denselben Regeln folgen (im letzten Kapitel endet die Folge).
            val command = when (direction) {
                SkipDirection.FORWARD -> PlaybackService.COMMAND_NEXT_CHAPTER
                SkipDirection.BACK -> PlaybackService.COMMAND_PREVIOUS_CHAPTER
            }
            withController { c -> c.sendCustomCommand(SessionCommand(command, Bundle.EMPTY), Bundle.EMPTY) }
            return
        }
        // Noch nicht geladen: an die Kapitelstelle legen, ohne zu starten. Hinter dem letzten Kapitel
        // gibt es dann nichts zu tun.
        val episode = episode(id) ?: return
        val target = ChapterNavigation.chapter(direction, episode.chapters, positionOf(id), episode.duration)
        if (target is SkipTarget.Position) moveTo(target.seconds)
    }

    /** Stelle der Folge [id]: live aus dem Player oder die gemerkte Position. */
    private fun positionOf(id: String): Double =
        if (isLoaded(id)) controller?.currentPosition?.div(1000.0) ?: position.value else resumePosition(id)

    /** Gemerkte Stelle, an der die Folge [id] fortgesetzt wird (0 = von vorn). */
    private fun resumePosition(id: String): Double =
        PlaybackRules.resumePosition(container.progress.get(id), episode(id)?.duration ?: 0.0)

    fun setSpeed(speed: Float) {
        container.settings.update { it.copy(speed = speed) }
        playerState.update { it.copy(speed = speed) }
        controller?.setPlaybackSpeed(speed)
    }

    fun cycleSleepTimer() {
        container.sleepTimer.value = SleepTimer.next(container.sleepTimer.value)
    }

    fun toggleAutoNext() {
        container.settings.update { it.copy(autoNext = !it.autoNext) }
    }

    // ---------- Archiv ----------

    fun setDone(id: String, done: Boolean) {
        container.progress.setDone(id, done)
        messageFlow.tryEmit(Message(if (done) R.string.marked_done else R.string.marked_undone))
    }

    fun download(id: String) {
        DownloadWorker.enqueueManual(app, id)
    }

    fun deleteDownload(id: String) {
        container.downloads.delete(id)
    }

    fun deleteAllDownloads() {
        container.downloads.downloaded.value.forEach(container.downloads::delete)
    }

    fun downloadBytes(): Long = container.downloads.totalBytes()

    /** Lädt den Suchtext (`suche.json`) beim ersten Suchen nach. */
    fun prepareSearch() {
        if (searchIndex.value == null) viewModelScope.launch { repository.refreshSearchIndex() }
    }

    /** Fragt die Podcast-Seite nach neuen Folgen. [silent] unterdrückt die Fehlermeldung beim App-Start. */
    fun refresh(silent: Boolean = false) {
        if (refreshState.value == RefreshState.LOADING) return
        refreshState.value = RefreshState.LOADING
        viewModelScope.launch {
            refreshState.value = try {
                EpisodeSync(app, container).run(notify = false)
                lastCheck.value = container.settings.lastCheckMs
                RefreshState.IDLE
            } catch (e: IOException) {
                if (!silent) messageFlow.tryEmit(Message(R.string.refresh_failed))
                RefreshState.FAILED
            }
        }
    }

    // ---------- Einstellungen ----------

    fun setAutoDownload(enabled: Boolean) {
        container.settings.update { it.copy(autoDownload = enabled) }
        if (enabled) {
            DownloadWorker.enqueueAuto(app, settings.value.wifiOnly, replace = true)
        } else {
            DownloadWorker.cancelAuto(app)
        }
    }

    fun setWifiOnly(enabled: Boolean) {
        container.settings.update { it.copy(wifiOnly = enabled) }
        if (settings.value.autoDownload) DownloadWorker.enqueueAuto(app, enabled, replace = true)
    }

    fun setKeepCount(count: Int) {
        container.settings.update { it.copy(keepCount = count) }
        DownloadWorker.cleanUp(container)
    }

    fun setNotifyNewEpisodes(enabled: Boolean) {
        container.settings.update { it.copy(notifyNewEpisodes = enabled) }
    }

    // ---------- Themenwünsche („Mehr dazu“) ----------

    val wishes: StateFlow<WishBook> = container.wishes.book
    val wishKey: StateFlow<KeyStatus> = container.wishes.key

    /** Stand von „Testen und speichern“. */
    sealed interface KeyTest {
        data object Idle : KeyTest
        data object Running : KeyTest
        data class Finished(val result: KeyResult) : KeyTest
    }

    private val keyTestState = MutableStateFlow<KeyTest>(KeyTest.Idle)
    val keyTest: StateFlow<KeyTest> = keyTestState.asStateFlow()

    /** Tipp auf „Mehr dazu“: wünschen, zurücknehmen oder wiederholen, je nach Stand. */
    fun tapWish(wish: TopicWish) {
        when (wishes.value.tap(wish, hasKey = wishKey.value.present)) {
            WishTap.WISH -> {
                container.wishes.wish(wish)
                messageFlow.tryEmit(Message(R.string.wish_noted))
            }
            WishTap.WITHDRAW -> container.wishes.withdraw(wish)
            WishTap.RETRY -> container.wishes.retry(wish)
            WishTap.SETUP, WishTap.NOTHING -> Unit
        }
    }

    fun testAndSaveKey(input: String) {
        if (keyTestState.value == KeyTest.Running) return
        keyTestState.value = KeyTest.Running
        viewModelScope.launch {
            val result = container.wishes.testAndSave(input)
            keyTestState.value = KeyTest.Finished(result)
            if (result == KeyResult.Saved) messageFlow.tryEmit(Message(R.string.wishes_key_saved))
        }
    }

    /** Der Ausgang des Tests wurde gesehen. */
    fun keyTestSeen() {
        keyTestState.update { if (it is KeyTest.Finished) KeyTest.Idle else it }
    }

    fun removeWishKey() {
        viewModelScope.launch { container.wishes.removeKey() }
    }

    // ---------- Selbst-Updater ----------

    val update: StateFlow<UpdateState> = container.updater.state

    /** Letzte Suche und jetziges Netz, für die Zeile „zuletzt gesucht“ unter „App-Update“. */
    val updateLog: StateFlow<UpdateLog> = container.updater.log
    val updateNetwork: StateFlow<UpdateNetwork> =
        container.updateNetworks.changes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), container.updateNetworks.current())

    /** Ausgang der letzten Installation, bis der Nutzer ihn geschlossen hat. */
    val updateReport: StateFlow<InstallReport?> = container.updater.report

    /** Die zuletzt begonnene Installation mit ihrem letzten Status. */
    val updateAttempt: StateFlow<InstallAttempt?> = container.updater.lastAttempt

    /** Offene Rückfrage des Systems zur Installation. */
    val updateConfirmation: StateFlow<InstallConfirmation?> = container.updater.confirmation

    /** Adresse, unter der sich die neueste APK von Hand laden lässt. */
    val manualUpdateUrl: String = container.updateSource.manualDownloadUrl

    private val mutableSettingsRequest = MutableStateFlow<SettingsRequest?>(null)

    /**
     * Soll die Oberfläche jetzt eine Systemeinstellung öffnen („Unbekannte Apps installieren“ für diese App oder
     * den Weg zu Samsungs Auto Blocker)? Sie tut es mit einem kurzen Hinweis und meldet es mit [settingsOpened].
     */
    val settingsRequest: StateFlow<SettingsRequest?> = mutableSettingsRequest.asStateFlow()

    private val autoBlockerLinks = AutoBlockerLinks(app)

    /** Samsung: Es kann einen Auto Blocker geben. Auf anderen Geräten bleibt der Updater wie bisher. */
    val autoBlockerApplies: Boolean = autoBlockerLinks.applies

    private val mutableAutoBlockerLink = MutableStateFlow<AutoBlockerLink?>(null)

    /** Der Weg zum Auto Blocker auf diesem Gerät (nur Samsung; wird im Hintergrund gesucht). */
    val autoBlockerLink: StateFlow<AutoBlockerLink?> = mutableAutoBlockerLink.asStateFlow()

    private val mutableAutoBlockerGuide = MutableStateFlow<AutoBlockerGuide?>(null)

    /** Anleitung zum Auto Blocker, die gerade zu sehen sein soll. */
    val autoBlockerGuide: StateFlow<AutoBlockerGuide?> = mutableAutoBlockerGuide.asStateFlow()

    private val installPermission = MutableStateFlow(false)

    /**
     * Soll erklärt werden, dass die Erlaubnis noch fehlt? Das geschieht, wenn der Nutzer aus der
     * Systemeinstellung zurückkommt, ohne sie eingeschaltet zu haben, oder wenn sie sich nicht öffnen ließ.
     */
    val showInstallPermission: StateFlow<Boolean> = installPermission.asStateFlow()

    // Die Systemeinstellung wurde geöffnet, die App aber noch nicht verlassen.
    private var installSettingsLaunched = false

    // Kommt die App beim nächsten Sichtbarwerden aus der Systemeinstellung zurück? Startet der Prozess mit
    // einem offenen Ja, hat das System ihn dort beendet (das tut es beim Umschalten der Erlaubnis).
    private var returningFromInstallSettings = container.updater.consentPending()

    private val dismissedUpdate = MutableStateFlow<String?>(null)

    /** Version, deren Hinweis-Karte der Nutzer mit „Später“ weggeklickt hat (gilt bis zum nächsten Start). */
    val dismissedUpdateVersion: StateFlow<String?> = dismissedUpdate.asStateFlow()

    fun checkForUpdate() = lookForUpdate(UpdateTrigger.BUTTON)

    /**
     * Sucht und lädt im WLAN gleich hier. Nicht im Bereich des ViewModels: Ein begonnener Download soll nicht
     * abbrechen, nur weil das Fenster geschlossen wird.
     */
    private fun lookForUpdate(trigger: UpdateTrigger) {
        container.scope.launch { UpdateCheck.run(app, container, trigger) }
    }

    /** „Jetzt laden“: ausdrücklicher Wunsch, also mit jeder Verbindung. */
    fun downloadUpdate() {
        UpdateDownloadWorker.enqueue(app, wifiOnly = false)
    }

    /**
     * Das Ja des Nutzers zur Installation (Benachrichtigung, Hinweis-Karte, Einstellungen, „Erneut
     * versuchen“). Die Erlaubnis wird jedes Mal neu geprüft – manche Telefone nehmen sie von selbst wieder weg.
     */
    fun installUpdate() {
        Notifications.cancelUpdate(app)
        when (InstallPermission.onRequest(container.updater.canInstall(), autoBlockerApplies)) {
            PermissionStep.OPEN_SETTINGS -> requestInstallSettings()
            PermissionStep.GUIDE_AUTO_BLOCKER -> showAutoBlockerGuide(AutoBlockerGuide.TURN_OFF)
            else -> startInstall()
        }
    }

    /**
     * Zeigt die Anleitung zum Auto Blocker (Samsung): vor dem Update zum Ausschalten, nach einer womöglich
     * gesperrten Installation ebenso, nach dem Update zum Wiedereinschalten. Umgeschaltet wird nur vom Nutzer.
     */
    fun showAutoBlockerGuide(guide: AutoBlockerGuide) {
        if (!autoBlockerApplies) return
        installPermission.value = false
        mutableAutoBlockerGuide.value = guide
        loadAutoBlockerLink()
    }

    /** „Zum Auto Blocker“ (bzw. zu „Sicherheit und Datenschutz“ oder den Einstellungen) in der Anleitung. */
    fun openAutoBlocker() {
        val guide = mutableAutoBlockerGuide.value ?: return
        val intent = mutableAutoBlockerLink.value?.intent ?: return
        mutableAutoBlockerGuide.value = null
        // Für das Update: Das Ja gilt weiter, nach der Rückkehr geht es von selbst weiter.
        if (guide == AutoBlockerGuide.TURN_OFF) container.updater.rememberConsent(SettingsStage.AUTO_BLOCKER)
        mutableSettingsRequest.value = SettingsRequest.AutoBlocker(intent, guide)
    }

    fun autoBlockerGuideDismissed() {
        val guide = mutableAutoBlockerGuide.value
        mutableAutoBlockerGuide.value = null
        if (guide == AutoBlockerGuide.TURN_OFF) container.updater.clearConsent()
    }

    private fun loadAutoBlockerLink() {
        if (!autoBlockerApplies || mutableAutoBlockerLink.value != null) return
        viewModelScope.launch(Dispatchers.IO) { mutableAutoBlockerLink.value = autoBlockerLinks.link() }
    }

    /** „Einstellung öffnen“ im Hinweis, dass die Erlaubnis noch fehlt. */
    fun openInstallPermissionSettings() = requestInstallSettings()

    private fun requestInstallSettings() {
        // Merken: Sobald die Erlaubnis umgeschaltet wird, kann das System die App beenden.
        container.updater.rememberConsent(SettingsStage.UNKNOWN_APPS)
        installPermission.value = false
        mutableAutoBlockerGuide.value = null
        mutableSettingsRequest.value = SettingsRequest.UnknownApps
    }

    /** Die Oberfläche hat versucht, [request] zu öffnen; [opened] sagt, ob es gelang. */
    fun settingsOpened(request: SettingsRequest, opened: Boolean) {
        mutableSettingsRequest.value = null
        if (opened) {
            if (request.continuesUpdate) installSettingsLaunched = true
            return
        }
        // Kein stilles Nichtstun: Hinweis bzw. Anleitung nennen den Weg von Hand.
        container.updater.logPermission("Systemeinstellung ließ sich nicht öffnen: $request")
        when (request) {
            SettingsRequest.UnknownApps -> installPermission.value = true
            is SettingsRequest.AutoBlocker -> mutableAutoBlockerGuide.value = request.guide
        }
    }

    private fun startInstall() {
        val updater = container.updater
        updater.clearConsent()
        installPermission.value = false
        mutableAutoBlockerGuide.value = null
        mutableSettingsRequest.value = null
        updater.acknowledgeReport()
        viewModelScope.launch { updater.install() }
    }

    fun installPermissionDismissed() {
        container.updater.clearConsent()
        installPermission.value = false
    }

    /** Die Oberfläche hat die Rückfrage des Systems geöffnet. */
    fun updateConfirmationShown() {
        Notifications.cancelUpdate(app)
        container.updater.confirmationShown()
    }

    /** „Abbrechen“ bei einer Installation, die hängt oder auf die Bestätigung wartet. */
    fun cancelUpdateInstall() {
        Notifications.cancelUpdate(app)
        container.updater.cancelInstall()
    }

    /** Der Nutzer hat den Ausgang der Installation gesehen und geschlossen. */
    fun dismissUpdateReport() {
        Notifications.cancelUpdate(app)
        container.updater.acknowledgeReport()
    }

    fun dismissUpdate(version: String) {
        dismissedUpdate.value = version
    }

    /** Die Oberfläche ist wieder sichtbar, z. B. nach der Rückkehr aus den Systemeinstellungen. */
    fun onResumed() {
        container.wishes.refresh()
        val updater = container.updater
        updater.uiVisible = true
        val returned = returningFromInstallSettings
        returningFromInstallSettings = false
        val step = InstallPermission.onResume(
            consentPending = updater.consentPending(),
            canInstall = updater.canInstall(),
            ready = update.value is UpdateState.Ready,
            returned = returned,
            stage = updater.consentStage(),
        )
        when (step) {
            // Erlaubnis da: ohne erneutes Tippen weiter, mit der schon geladenen APK.
            PermissionStep.INSTALL -> {
                updater.logPermission("Erlaubnis erteilt – Installation geht weiter")
                startInstall()
            }
            PermissionStep.EXPLAIN_DENIED -> {
                updater.logPermission("Zurück aus der Systemeinstellung, Installieren ist weiter nicht erlaubt")
                installPermission.value = true
            }
            // Samsung, zurück vom Auto Blocker: Jetzt fehlt womöglich nur noch die Erlaubnis für diese App.
            PermissionStep.OPEN_SETTINGS -> {
                updater.logPermission("Zurück vom Auto Blocker, weiter zu „Unbekannte Apps installieren“")
                requestInstallSettings()
            }
            PermissionStep.FORGET -> installPermissionDismissed()
            PermissionStep.GUIDE_AUTO_BLOCKER, PermissionStep.NONE -> Unit
        }
        // Bei jedem Sichtbarwerden, nicht nur beim Start: Die App bleibt oft tagelang im Speicher. Ein Ja des
        // Nutzers zur bereitliegenden Version geht vor; eine Suche könnte sie durch eine neuere ersetzen.
        if (step == PermissionStep.NONE && !updater.consentPending()) lookForUpdate(UpdateTrigger.OPENED)
        if (updater.installStalled()) {
            // Die Sitzung ist weg. Kurz warten: Die Meldung des Systems dazu kann noch unterwegs sein.
            viewModelScope.launch {
                delay(STALLED_GRACE_MS)
                updater.settleStalled()
            }
        }
    }

    fun onPaused() {
        container.updater.uiVisible = false
        // Erst wenn die App wirklich verlassen wurde, zählt das nächste Sichtbarwerden als Rückkehr.
        if (installSettingsLaunched) {
            installSettingsLaunched = false
            returningFromInstallSettings = true
        }
    }

    fun setAutoUpdate(enabled: Boolean) {
        container.settings.update { it.copy(autoUpdate = enabled) }
        if (!enabled) {
            UpdateDownloadWorker.cancel(app)
        } else {
            lookForUpdate(UpdateTrigger.OPENED)
        }
    }

    /** Die Frage nach der Benachrichtigungs-Berechtigung wurde beantwortet oder weggeklickt. */
    fun notificationPromptHandled() {
        container.settings.notificationPromptHandled = true
        notificationPrompt.value = false
    }

    // Der Start steht bewusst am Ende der Klasse: Eigenschaften werden in Kotlin der Reihe nach belegt, und
    // connect() sowie die hier gestarteten Coroutinen greifen auf alles zu, was oben deklariert ist.
    init {
        connect()
        // Samsung: den Weg zum Auto Blocker vorab suchen (für die Anleitung und die Zeile unter „App-Update“).
        loadAutoBlockerLink()
        viewModelScope.launch {
            repository.ensureLoaded()
            refresh(silent = true)
        }
        viewModelScope.launch {
            episodes.collect { list -> if (selected.value == null && list.isNotEmpty()) selectInitial(list) }
        }
        viewModelScope.launch {
            position.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { watched ->
                while (watched) {
                    val c = controller
                    if (c != null && c.currentMediaItem != null) position.value = c.currentPosition / 1000.0
                    delay(if (c?.isPlaying == true) 200L else 500L)
                }
            }
        }
    }
}
