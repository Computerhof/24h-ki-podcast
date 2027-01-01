package io.github.computerhof.kipodcast.playback

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import io.github.computerhof.kipodcast.core.SkipDirection
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.IdentityHashMap

/**
 * Fängt „Weiter“/„Zurück“ (Lenkradtasten, Kopfhörer, Sperrbildschirm, Medienkarte, Android Auto)
 * ab und reicht sie an [onSkip] weiter; dort entscheidet der Wiedergabedienst, wohin der Sprung führt.
 * Die Wiedergabeliste enthält immer nur eine Folge; ohne diese Klasse gäbe es deshalb gar keine
 * Weiter-/Zurück-Tasten.
 *
 * Alle vier Befehle der Mediensitzung landen hier – „nächster/voriger Titel“ ebenso wie „nächster/
 * voriger Eintrag“ –, gleich ob sie als Medientaste, über die klassische Mediensitzung oder von einem
 * Media3-Controller kommen. Vor- und Zurückspulen bleibt bei 30 Sekunden; [onSeekStep] erfährt davon
 * nur, damit der Dienst es mitschreiben kann.
 */
@UnstableApi
class ChapterPlayer(
    player: Player,
    private val onSkip: (SkipDirection) -> Unit,
    private val onSeekStep: (SkipDirection) -> Unit = {},
) : ForwardingPlayer(player) {

    private val proxies = IdentityHashMap<Player.Listener, Player.Listener>()

    override fun getAvailableCommands(): Player.Commands = withSkipCommands(super.getAvailableCommands())

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    override fun hasNextMediaItem(): Boolean = wrappedPlayer.currentMediaItem != null

    override fun hasPreviousMediaItem(): Boolean = wrappedPlayer.currentMediaItem != null

    override fun seekToNext() = skip(SkipDirection.FORWARD)

    override fun seekToNextMediaItem() = skip(SkipDirection.FORWARD)

    override fun seekToPrevious() = skip(SkipDirection.BACK)

    override fun seekToPreviousMediaItem() = skip(SkipDirection.BACK)

    override fun seekForward() {
        onSeekStep(SkipDirection.FORWARD)
        super.seekForward()
    }

    override fun seekBack() {
        onSeekStep(SkipDirection.BACK)
        super.seekBack()
    }

    private fun skip(direction: SkipDirection) {
        if (wrappedPlayer.currentMediaItem != null) onSkip(direction)
    }

    private fun withSkipCommands(commands: Player.Commands): Player.Commands {
        if (wrappedPlayer.currentMediaItem == null) return commands
        return commands.buildUpon()
            .addAll(
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                // Solange der Anfang der Datei lädt, meldet ExoPlayer diese drei nicht, und die
                // Mediensitzung verwirft Spultasten und Zeitleiste ohne Fehler. Ausführen kann ExoPlayer
                // sie trotzdem: Er merkt sich die Stelle und beginnt dort.
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            )
            .build()
    }

    /*
     * Die Mediensitzung übernimmt die verfügbaren Befehle aus dem Ereignis
     * onAvailableCommandsChanged und nicht aus getAvailableCommands(). Deshalb bekommt jeder Zuhörer
     * einen Stellvertreter, der in genau diesem Ereignis diese Befehle ergänzt und alles
     * andere unverändert durchreicht.
     */
    override fun addListener(listener: Player.Listener) {
        val proxy = Proxy.newProxyInstance(
            Player.Listener::class.java.classLoader,
            arrayOf(Player.Listener::class.java),
        ) { self, method, args ->
            val arguments: Array<Any?> = args ?: arrayOfNulls(0)
            if (method.declaringClass == Any::class.java) {
                return@newProxyInstance when (method.name) {
                    "equals" -> self === arguments.getOrNull(0)
                    "hashCode" -> System.identityHashCode(self)
                    else -> "ChapterPlayerListener(" + listener.javaClass.name + ")"
                }
            }
            if (arguments.size == 1 && arguments[0] is Player.Commands) {
                arguments[0] = withSkipCommands(arguments[0] as Player.Commands)
            }
            try {
                method.invoke(listener, *arguments)
            } catch (e: InvocationTargetException) {
                throw e.targetException ?: e
            }
        } as Player.Listener
        proxies[listener] = proxy
        super.addListener(proxy)
    }

    override fun removeListener(listener: Player.Listener) {
        proxies.remove(listener)?.let { super.removeListener(it) }
    }
}
