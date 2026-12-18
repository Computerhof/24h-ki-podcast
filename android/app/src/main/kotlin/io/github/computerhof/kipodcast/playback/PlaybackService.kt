package io.github.computerhof.kipodcast.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.AutoSkipGesture
import io.github.computerhof.kipodcast.core.BrowseTree
import io.github.computerhof.kipodcast.core.ChapterNavigation
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.MediaIds
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.RemoteCommand
import io.github.computerhof.kipodcast.core.RemoteSkip
import io.github.computerhof.kipodcast.core.SkipDirection
import io.github.computerhof.kipodcast.core.SkipTarget
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.ui.MainActivity
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Wiedergabe im Hintergrund. Stellt die Mediensitzung (Sperrbildschirm, Bluetooth, Kopfhörer) und
 * den Browse-Baum für Android Auto bereit, merkt sich die Position je Folge und setzt die Regeln
 * des Web-Players um (gehört kurz vor Schluss, „Danach: nächste ungehörte“, Schlaf-Timer).
 *
 * „Weiter“/„Zurück“ springen wie im Hörbuch kapitelweise ([ChapterNavigation]) – in der App wie in der
 * Mediensteuerung des Systems (Medienkarte, Sperrbildschirm, Medientasten). Nur für Android Auto gilt:
 * ein Druck ±30 Sekunden, ein Doppeldruck ein Kapitel ([AutoSkipGesture]). Wer was bekommt, entscheidet
 * [RemoteSkip] nach dem Absender.
 */
@UnstableApi
class PlaybackService : MediaLibraryService() {
    private lateinit var container: AppContainer
    private lateinit var items: MediaItemFactory
    private lateinit var exoPlayer: ExoPlayer
    private lateinit var player: ChapterPlayer
    private lateinit var session: MediaLibrarySession

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    /** Folge, die gerade im Player liegt. */
    private var current: Episode? = null
    private var shownChapter = -1
    private var lastSavedPosition = -1.0

    /** Kapitel, an dessen Ende der Schlaf-Timer „Kapitelende“ anhält. */
    private var sleepChapter = -1

    private val back30 = SessionCommand(COMMAND_BACK_30, Bundle.EMPTY)
    private val forward30 = SessionCommand(COMMAND_FORWARD_30, Bundle.EMPTY)
    private val previousChapter = SessionCommand(COMMAND_PREVIOUS_CHAPTER, Bundle.EMPTY)
    private val nextChapter = SessionCommand(COMMAND_NEXT_CHAPTER, Bundle.EMPTY)
    private val toggle = SessionCommand(COMMAND_TOGGLE, Bundle.EMPTY)
    private val playLatest = SessionCommand(COMMAND_PLAY_LATEST, Bundle.EMPTY)

    /** Belegung von „Weiter“/„Zurück“ je Absender; für Android Auto Einzel- und Doppeldruck. */
    private val remoteSkip = RemoteSkip(AutoSkipGesture(nowMs = SystemClock::elapsedRealtime))

    /** Medientaste, die gerade verarbeitet wird (Name und Absender), mit ihrem Zeitpunkt. */
    private var pendingKey: Pair<String, Long>? = null

    /** Absender eines Befehls, den die Sitzung nicht selbst als laufende Anfrage führt. */
    private var explicitOrigin: String? = null

    override fun onCreate() {
        super.onCreate()
        container = appContainer
        items = MediaItemFactory(this, container.downloads)

        exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(PlaybackRules.SKIP_SECONDS * 1000L)
            .setSeekForwardIncrementMs(PlaybackRules.SKIP_SECONDS * 1000L)
            .build()
        exoPlayer.setPlaybackSpeed(container.settings.settings.value.speed)
        exoPlayer.addListener(playerListener)

        player = ChapterPlayer(exoPlayer, ::onSkipRequested, ::onSeekStepRequested)

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaLibrarySession.Builder(this, player, LibraryCallback())
            .setSessionActivity(openApp)
            .setMediaButtonPreferences(mediaButtons())
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification)
            },
        )

        observeLibraryChanges()
        observeSleepTimer()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession = session

    override fun onDestroy() {
        savePosition()
        scope.cancel()
        session.release()
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        container.nowPlaying.value = NowPlaying()
        ExternalControls.refresh(this)
        super.onDestroy()
    }

    /**
     * Tasten neben Play/Pause. „Zurück“/„Weiter“ belegen die Hauptplätze von selbst (Kapitel; in
     * Android Auto ein Druck ±30 Sekunden, Doppeldruck Kapitel); ±30 Sekunden kommen zusätzlich als
     * eigene Befehle auf die Nebenplätze.
     */
    private fun mediaButtons(): List<CommandButton> = listOf(
        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_30)
            .setDisplayName(getString(R.string.action_back_30))
            .setSessionCommand(back30)
            .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
            .setDisplayName(getString(R.string.action_forward_30))
            .setSessionCommand(forward30)
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build(),
    )

    // ---------- Wiedergabe-Ereignisse ----------

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId?.let(MediaIds::episodeIdOf)
            if (id == current?.id) return // nur die Kapitel-Anzeige wurde aktualisiert
            current = id?.let { container.repository.episode(it) }
            shownChapter = current?.let { PlaybackRules.chapterIndex(it.chapters, positionSeconds()) } ?: -1
            lastSavedPosition = -1.0
            if (id != null) {
                container.settings.lastPlayedEpisodeId = id
                Notifications.cancelNewEpisode(this@PlaybackService)
            }
            if (container.sleepTimer.value == SleepTimer.ChapterEnd) sleepChapter = shownChapter
            session.notifyChildrenChanged(MediaIds.CHAPTERS, current?.chapters?.size ?: 0, null)
            publishState()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startTicker() else {
                ticker?.cancel()
                savePosition()
            }
            publishState()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK) return
            updateChapter()
            // Nach einem Sprung gilt „Kapitelende“ für das Kapitel, in dem man jetzt ist.
            if (container.sleepTimer.value == SleepTimer.ChapterEnd) sleepChapter = shownChapter
            savePosition()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) onEpisodeEnded()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            val speed = PlaybackRules.nearestSpeed(playbackParameters.speed)
            if (speed != container.settings.settings.value.speed) {
                container.settings.update { it.copy(speed = speed) }
            }
        }
    }

    private fun positionSeconds(): Double = exoPlayer.currentPosition / 1000.0

    /** Meldet Folge, Kapitel und Wiedergabe/Pause an die Bedienelemente außerhalb der App. */
    private fun publishState() {
        val state = NowPlaying(current?.id, exoPlayer.isPlaying, shownChapter)
        if (container.nowPlaying.value == state) return
        container.nowPlaying.value = state
        ExternalControls.refresh(this)
    }

    /**
     * Auftrag von außerhalb der Oberfläche (Kachel in den Schnelleinstellungen). Läuft etwas, hält er
     * an. Sonst geht es mit der Folge im Player weiter – liegt keine darin, mit der zuletzt gehörten,
     * der nächsten ungehörten oder der neuesten. Mit [latest] spielt in jedem Fall die neueste Folge.
     * Gibt zurück, ob es etwas zu tun gab.
     */
    private suspend fun playFromOutside(latest: Boolean): Boolean {
        val active = exoPlayer.playWhenReady &&
            (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING)
        if (active && !latest) {
            exoPlayer.pause()
            return true
        }
        val episodes = episodes()
        val target = (if (latest) episodes.firstOrNull() else current ?: fallbackEpisode(episodes)) ?: return false
        if (target.id != current?.id || exoPlayer.mediaItemCount == 0) {
            savePosition()
            val start = PlaybackRules.resumePosition(container.progress.get(target.id), target.duration)
            exoPlayer.setMediaItem(
                items.playable(target, PlaybackRules.chapterIndex(target.chapters, start)),
                (start * 1000).toLong(),
            )
        } else if (exoPlayer.playbackState == Player.STATE_ENDED) {
            exoPlayer.seekTo(0)
        }
        exoPlayer.prepare()
        exoPlayer.play()
        return true
    }

    /** Länge der laufenden Folge in Sekunden; 0, solange sie niemand kennt. */
    private fun durationSeconds(): Double {
        val known = exoPlayer.duration
        return if (known != C.TIME_UNSET && known > 0) known / 1000.0 else current?.duration ?: 0.0
    }

    // ---------- „Weiter“ und „Zurück“ ----------

    /**
     * „Weiter“/„Zurück“ kam über die Mediensitzung: Medienkarte, Sperrbildschirm, Kopfhörer, Uhr oder
     * Auto. Der Absender entscheidet über die Belegung.
     */
    private fun onSkipRequested(direction: SkipDirection) {
        val controller = session.controllerForCurrentRequest
        skip(direction, sender = controller?.packageName, origin = originOf(controller))
    }

    /** Vor-/Zurückspulen kam über die Mediensitzung; es bleibt bei 30 Sekunden und wird nur mitgeschrieben. */
    private fun onSeekStepRequested(direction: SkipDirection) {
        if (exoPlayer.currentMediaItem == null) return
        val origin = explicitOrigin ?: originOf(session.controllerForCurrentRequest)
        note(RemoteCommand.step(direction), origin, positionSeconds(), target = null)
    }

    /** Lenkrad und Bildschirmtasten von Android Auto kommen über dessen Begleit-App auf dem Telefon. */
    private fun isAndroidAuto(controller: MediaSession.ControllerInfo): Boolean =
        RemoteSkip.isAndroidAuto(controller.packageName)

    /**
     * Absender, wie er im Protokoll steht. Befehle der System-UI (Medienkarte, Sperrbildschirm), der
     * Benachrichtigung und alle Medientasten führt Media3 unter dem eigenen Controller der
     * Benachrichtigung aus – sie heißen hier „system“.
     */
    private fun originOf(controller: MediaSession.ControllerInfo?): String = when {
        controller == null -> "?"
        session.isMediaNotificationController(controller) -> ORIGIN_SYSTEM
        else -> controller.packageName
    }

    /** Führt [block] aus und nennt dabei [controller] als Absender dessen, was der Player mitschreibt. */
    private inline fun withOrigin(controller: MediaSession.ControllerInfo, block: () -> Unit) {
        explicitOrigin = originOf(controller)
        try {
            block()
        } finally {
            explicitOrigin = null
        }
    }

    /**
     * Schreibt einen Befehl von außen mit: ins Systemprotokoll (`adb logcat -s KiPodcastPlayback`) und
     * in die Liste, die die App unter „Über die App“ zeigt.
     */
    private fun note(kind: RemoteCommand.Kind, origin: String, from: Double, target: SkipTarget?) {
        val key = pendingKey?.takeIf { SystemClock.elapsedRealtime() - it.second <= KEY_WINDOW_MS }?.first
        pendingKey = null
        val command = RemoteCommand(System.currentTimeMillis(), kind, origin, key, from, target)
        Log.i(TAG, command.line())
        container.noteRemoteCommand(command)
    }

    /**
     * Führt einen Sprung aus. [sender] ist das Paket des Absenders: Kommt der Sprung von Android Auto,
     * zählt ein einzelner Druck 30 Sekunden und erst der Doppeldruck ein Kapitel; für jeden anderen –
     * auch ohne Angabe – geht es kapitelweise. Mit [origin] wird der Sprung mitgeschrieben.
     */
    private fun skip(direction: SkipDirection, sender: String?, origin: String?) {
        if (exoPlayer.currentMediaItem == null) return
        val position = positionSeconds()
        val target = remoteSkip.target(
            direction,
            sender,
            current?.id,
            current?.chapters.orEmpty(),
            position,
            durationSeconds(),
        )
        if (origin != null) {
            note(RemoteCommand.skip(direction, RemoteSkip.isAndroidAuto(sender)), origin, position, target)
        }
        when (target) {
            is SkipTarget.Position -> exoPlayer.seekTo((target.seconds * 1000).toLong())
            SkipTarget.EpisodeEnd -> finishEpisode(skipped = true)
            SkipTarget.Stay -> Unit
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                tick()
                delay(TICK_MS)
            }
        }
    }

    private fun tick() {
        val episode = current ?: return
        val position = positionSeconds()
        updateChapter()

        val progress = container.progress.get(episode.id)
        if (!progress.done) {
            if (PlaybackRules.isFinished(position, episode.duration)) {
                container.progress.setDone(episode.id, true)
            } else if (abs(position - lastSavedPosition) > SAVE_EVERY_SECONDS) {
                savePosition()
            }
        }

        if (container.sleepTimer.value == SleepTimer.ChapterEnd &&
            PlaybackRules.reachedChapterEnd(episode.chapters, sleepChapter, position)
        ) {
            exoPlayer.pause()
            container.sleepTimer.value = SleepTimer.Off
        }
    }

    /** Zeigt das laufende Kapitel als Titel an (Sperrbildschirm, Auto), ohne die Wiedergabe zu stören. */
    private fun updateChapter() {
        val episode = current ?: return
        val index = PlaybackRules.chapterIndex(episode.chapters, positionSeconds())
        if (index == shownChapter) return
        shownChapter = index
        publishState()
        val item = exoPlayer.currentMediaItem ?: return
        if (exoPlayer.mediaItemCount == 0) return
        // Gleiche Audio-Adresse, nur neue Metadaten: ExoPlayer spielt dabei ohne Unterbrechung weiter.
        exoPlayer.replaceMediaItem(
            exoPlayer.currentMediaItemIndex,
            item.buildUpon().setMediaMetadata(items.nowPlaying(episode, index)).build(),
        )
    }

    private fun savePosition() {
        val episode = current ?: return
        val position = positionSeconds()
        if (position <= 0 || container.progress.get(episode.id).done) return
        if (exoPlayer.playbackState == Player.STATE_ENDED) return
        container.progress.setPosition(episode.id, position)
        lastSavedPosition = position
    }

    private fun onEpisodeEnded() = finishEpisode(skipped = false)

    /**
     * Die Folge ist zu Ende – von selbst oder weil im letzten Kapitel „Weiter“ gedrückt wurde
     * ([skipped]). Sie gilt als gehört; mit „Danach: nächste ungehörte“ läuft die nächste Folge an,
     * sonst bleibt die Wiedergabe am Ende stehen.
     */
    private fun finishEpisode(skipped: Boolean) {
        val episode = current ?: return
        container.progress.setDone(episode.id, true)
        // Wer mit Schlaf-Timer hört, will am Ende Ruhe und keine weitere Folge. Wer selbst
        // weiterdrückt, will weiterhören; dann läuft auch der Timer weiter.
        val sleeping = container.sleepTimer.value != SleepTimer.Off
        val advance = container.settings.settings.value.autoNext && (skipped || !sleeping)
        val next = if (advance) {
            PlaybackRules.nextUnplayed(container.repository.episodes.value, episode.id, container.progress::get)
        } else {
            null
        }
        if (next == null) {
            container.sleepTimer.value = SleepTimer.Off
            if (skipped) {
                // „Ende der Folge“: anhalten und ans Ende stellen.
                exoPlayer.pause()
                val end = exoPlayer.duration
                if (end != C.TIME_UNSET && end > 0) exoPlayer.seekTo(end)
            }
            return
        }
        val start = PlaybackRules.resumePosition(container.progress.get(next.id), next.duration)
        exoPlayer.setMediaItem(
            items.playable(next, PlaybackRules.chapterIndex(next.chapters, start)),
            (start * 1000).toLong(),
        )
        exoPlayer.prepare()
        // Nach einem Druck auf „Weiter“ bleibt es bei Wiedergabe oder Pause, wie es vorher war.
        if (!skipped) exoPlayer.play()
    }

    // ---------- Schlaf-Timer und Browse-Baum aktuell halten ----------

    private fun observeSleepTimer() {
        scope.launch {
            container.sleepTimer.collectLatest { timer ->
                when (timer) {
                    is SleepTimer.Minutes -> {
                        delay((timer.endsAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                        exoPlayer.pause()
                        container.sleepTimer.compareAndSet(timer, SleepTimer.Off)
                    }
                    SleepTimer.ChapterEnd -> sleepChapter =
                        current?.let { PlaybackRules.chapterIndex(it.chapters, positionSeconds()) } ?: -1
                    SleepTimer.Off -> sleepChapter = -1
                }
            }
        }
    }

    /** Meldet Android Auto, wenn sich Folgenliste oder „gehört“-Stände ändern. */
    private fun observeLibraryChanges() {
        scope.launch {
            container.repository.ensureLoaded()
            combine(container.repository.episodes, container.progress.all) { episodes, progress ->
                episodes.map { it.id } to progress.filterValues { it.done }.keys
            }.distinctUntilChanged().drop(1).collectLatest { (ids, _) ->
                session.notifyChildrenChanged(MediaIds.LATEST, minOf(ids.size, BrowseTree.LATEST_LIMIT), null)
                session.notifyChildrenChanged(MediaIds.UNPLAYED, ids.size, null)
                session.notifyChildrenChanged(MediaIds.ARCHIVE, ids.size, null)
            }
        }
    }

    // ---------- Folgen auflösen ----------

    /** Folgenliste, notfalls frisch geladen (z. B. wenn Android Auto die App kalt startet). */
    private suspend fun episodes(): List<Episode> {
        val cached = container.repository.ensureLoaded()
        if (cached.isNotEmpty()) return cached
        try {
            container.repository.refresh()
        } catch (e: IOException) {
            // offline und noch nie geladen: dann gibt es nichts anzubieten
        }
        return container.repository.episodes.value
    }

    private fun tree(episodes: List<Episode>) = BrowseTree(episodes, container.progress::get, current?.id)

    /** Eine abspielbare Folge samt Startposition in Millisekunden. */
    private class Resolved(val item: MediaItem, val startMs: Long)

    /**
     * Macht aus einer Anfrage (Kennung aus Browse-Baum oder Oberfläche, oder ein Suchbegriff vom
     * Sprachassistenten) eine abspielbare Folge. Ohne passenden Treffer: die nächste ungehörte.
     */
    private fun resolve(episodes: List<Episode>, request: MediaItem, requestedStartMs: Long): Resolved? {
        val tree = tree(episodes)
        var chapter = -1
        val episode: Episode? = when (val ref = MediaIds.parse(request.mediaId)) {
            is MediaIds.Ref.EpisodeRef -> tree.episode(ref.id)
            is MediaIds.Ref.ChapterRef -> tree.episode(ref.episodeId)?.also { e ->
                if (ref.index in e.chapters.indices) chapter = ref.index
            }
            else -> {
                val query = request.requestMetadata.searchQuery.orEmpty()
                tree.search(query, container.repository.searchIndex.value).firstOrNull()?.episode
                    ?: fallbackEpisode(episodes)
            }
        }
        if (episode == null) return null

        val startSeconds = when {
            requestedStartMs != C.TIME_UNSET -> requestedStartMs / 1000.0
            chapter >= 0 -> episode.chapters[chapter].start
            else -> PlaybackRules.resumePosition(container.progress.get(episode.id), episode.duration)
        }
        val index = PlaybackRules.chapterIndex(episode.chapters, startSeconds)
        return Resolved(items.playable(episode, index), (startSeconds * 1000).toLong())
    }

    /** Zuletzt gehörte, noch nicht fertige Folge; sonst die nächste ungehörte; sonst die neueste. */
    private fun fallbackEpisode(episodes: List<Episode>): Episode? {
        val last = container.settings.lastPlayedEpisodeId?.let { id -> episodes.firstOrNull { it.id == id } }
        if (last != null && !container.progress.get(last.id).done) return last
        return PlaybackRules.nextUnplayed(episodes, null, container.progress::get) ?: episodes.firstOrNull()
    }

    // ---------- Mediensitzung und Browse-Baum ----------

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(back30)
                .add(forward30)
                .add(previousChapter)
                .add(nextChapter)
                .add(toggle)
                .add(playLatest)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                // Die ±30-s-Tasten der Medienkarte und von Android Auto.
                COMMAND_BACK_30 -> withOrigin(controller) { player.seekBack() }
                COMMAND_FORWARD_30 -> withOrigin(controller) { player.seekForward() }
                // Die Kapiteltasten der App und des Widgets: immer kapitelweise, egal wer sie schickt.
                COMMAND_PREVIOUS_CHAPTER -> skip(SkipDirection.BACK, sender = null, origin = null)
                COMMAND_NEXT_CHAPTER -> skip(SkipDirection.FORWARD, sender = null, origin = null)
                // Kachel: Die Antwort kommt erst, wenn die Folge im Player liegt und die Wiedergabe angefordert ist.
                COMMAND_TOGGLE, COMMAND_PLAY_LATEST -> return scope.future {
                    val done = playFromOutside(latest = customCommand.customAction == COMMAND_PLAY_LATEST)
                    SessionResult(if (done) SessionResult.RESULT_SUCCESS else SessionError.ERROR_BAD_VALUE)
                }
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /**
         * Medientasten (Bluetooth-Kopfhörer, Tastatur, Benachrichtigung). Media3 behandelt sie selbst
         * und führt sie unter dem Controller der Benachrichtigung aus: „Weiter“/„Zurück“ landen damit
         * bei [onSkipRequested] und springen kapitelweise. Hier wird nur notiert, welche Taste von wem
         * kam, damit es im Protokoll steht.
         *
         * Ausnahme Android Auto: Reicht es einen Tastendruck als Medientaste durch, würde Media3 ihn
         * ebenfalls der Benachrichtigung zurechnen. Deshalb gilt hier dieselbe Regel wie bei den
         * Bildschirmtasten im Auto: ein Druck ±30 Sekunden, Doppeldruck Kapitel.
         */
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            val event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
            val firstDown = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
            if (firstDown && event.keyCode in SKIP_KEYS) {
                val name = KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_")
                pendingKey = "$name ${controllerInfo.packageName}" to SystemClock.elapsedRealtime()
            }
            if (!isAndroidAuto(controllerInfo)) return false
            val direction = when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> SkipDirection.FORWARD
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> SkipDirection.BACK
                else -> return false
            }
            if (firstDown) skip(direction, sender = controllerInfo.packageName, origin = controllerInfo.packageName)
            return true
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // Android Auto soll Ordner und Folgen als Listen zeigen (lange Titel, kein Kachelraster).
            val extras = Bundle().apply {
                putInt(
                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                )
                putInt(
                    MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                    MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                )
            }
            val rootParams = LibraryParams.Builder().setExtras(extras).build()
            return Futures.immediateFuture(LibraryResult.ofItem(items.root(), rootParams))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val children = tree(episodes()).children(parentId)
                ?: return@future LibraryResult.ofError<ImmutableList<MediaItem>>(SessionError.ERROR_BAD_VALUE)
            val from = (page.toLong() * pageSize).coerceIn(0L, children.size.toLong()).toInt()
            val to = (from.toLong() + pageSize).coerceIn(from.toLong(), children.size.toLong()).toInt()
            LibraryResult.ofItemList(children.subList(from, to).map(items::browseItem), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            if (mediaId == MediaIds.ROOT) return@future LibraryResult.ofItem(items.root(), null)
            val node = tree(episodes()).item(mediaId)
                ?: return@future LibraryResult.ofError<MediaItem>(SessionError.ERROR_BAD_VALUE)
            LibraryResult.ofItem(items.browseItem(node), null)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = scope.future {
            val hits = tree(episodes()).search(query, container.repository.searchIndex.value)
            session.notifySearchResultChanged(browser, query, hits.size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val hits = tree(episodes()).search(query, container.repository.searchIndex.value)
            val from = (page.toLong() * pageSize).coerceIn(0L, hits.size.toLong()).toInt()
            val to = (from.toLong() + pageSize).coerceIn(from.toLong(), hits.size.toLong()).toInt()
            LibraryResult.ofItemList(hits.subList(from, to).map(items::browseItem), params)
        }

        /** Einträge aus dem Browse-Baum haben keine Audio-Adresse; hier wird sie ergänzt. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = scope.future {
            val episodes = episodes()
            mediaItems.mapNotNull { resolve(episodes, it, C.TIME_UNSET)?.item }
        }

        /** Es spielt immer genau eine Folge; die Startposition ist die gemerkte Stelle oder der Kapitelanfang. */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            savePosition()
            val request = mediaItems.getOrNull(startIndex) ?: mediaItems.firstOrNull()
            val resolved = request?.let { resolve(episodes(), it, startPositionMs) }
                ?: throw UnsupportedOperationException("Unbekannte Folge")
            MediaSession.MediaItemsWithStartPosition(listOf(resolved.item), 0, resolved.startMs)
        }

        /** Kopfhörertaste oder Android Auto ohne laufende App: die zuletzt gehörte Folge fortsetzen. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val episodes = episodes()
            val episode = fallbackEpisode(episodes) ?: throw UnsupportedOperationException("Keine Folge")
            val request = MediaItem.Builder().setMediaId(MediaIds.episode(episode.id)).build()
            val resolved = resolve(episodes, request, C.TIME_UNSET)
                ?: throw UnsupportedOperationException("Keine Folge")
            MediaSession.MediaItemsWithStartPosition(listOf(resolved.item), 0, resolved.startMs)
        }
    }

    companion object {
        const val COMMAND_BACK_30 = "io.github.computerhof.kipodcast.BACK_30"
        const val COMMAND_FORWARD_30 = "io.github.computerhof.kipodcast.FORWARD_30"
        const val COMMAND_PREVIOUS_CHAPTER = "io.github.computerhof.kipodcast.PREVIOUS_CHAPTER"
        const val COMMAND_NEXT_CHAPTER = "io.github.computerhof.kipodcast.NEXT_CHAPTER"

        /** Abspielen oder anhalten, je nachdem; ohne Folge im Player die zuletzt gehörte oder die neueste. */
        const val COMMAND_TOGGLE = "io.github.computerhof.kipodcast.TOGGLE"

        /** Die neueste Folge abspielen. */
        const val COMMAND_PLAY_LATEST = "io.github.computerhof.kipodcast.PLAY_LATEST"

        /** Kennung im Systemprotokoll: `adb logcat -s KiPodcastPlayback`. */
        private const val TAG = "KiPodcastPlayback"

        /** Absender im Protokoll für alles, was Media3 unter dem Controller der Benachrichtigung ausführt. */
        const val ORIGIN_SYSTEM = "system"

        /** So lange gehört ein Befehl noch zu der Medientaste, die ihn ausgelöst hat. */
        private const val KEY_WINDOW_MS = 500L

        /** Medientasten, die springen oder spulen. */
        private val SKIP_KEYS = setOf(
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD,
            KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND,
        )

        private const val TICK_MS = 250L
        private const val SAVE_EVERY_SECONDS = 5.0
    }
}
