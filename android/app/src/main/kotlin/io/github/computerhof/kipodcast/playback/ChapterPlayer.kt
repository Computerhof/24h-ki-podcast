package io.github.computerhof.kipodcast.playback

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import io.github.computerhof.kipodcast.core.Chapter
import io.github.computerhof.kipodcast.core.PlaybackRules
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.IdentityHashMap

/**
 * Macht aus „Weiter“/„Zurück“ (Lenkradtasten, Kopfhörer, Sperrbildschirm, Android Auto) einen
 * Sprung zum nächsten/vorigen Kapitel. Die Wiedergabeliste enthält immer nur eine Folge; ohne diese
 * Klasse gäbe es deshalb gar keine Weiter-/Zurück-Tasten.
 */
@UnstableApi
class ChapterPlayer(
    player: Player,
    private val chapters: () -> List<Chapter>,
) : ForwardingPlayer(player) {

    private val proxies = IdentityHashMap<Player.Listener, Player.Listener>()

    override fun getAvailableCommands(): Player.Commands = withChapterCommands(super.getAvailableCommands())

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    override fun hasNextMediaItem(): Boolean = wrappedPlayer.currentMediaItem != null

    override fun hasPreviousMediaItem(): Boolean = wrappedPlayer.currentMediaItem != null

    override fun seekToNext() = jump(+1)

    override fun seekToNextMediaItem() = jump(+1)

    override fun seekToPrevious() = jump(-1)

    override fun seekToPreviousMediaItem() = jump(-1)

    private fun jump(delta: Int) {
        val list = chapters()
        if (list.isEmpty()) return
        val position = wrappedPlayer.currentPosition / 1000.0
        // Im letzten Kapitel gibt es kein „Weiter“; die Folge läuft einfach zu Ende.
        if (delta > 0 && !PlaybackRules.hasNextChapter(list, position)) return
        val target = PlaybackRules.chapterJumpTarget(list, position, delta)
        wrappedPlayer.seekTo((target * 1000).toLong())
    }

    private fun withChapterCommands(commands: Player.Commands): Player.Commands {
        if (wrappedPlayer.currentMediaItem == null) return commands
        return commands.buildUpon()
            .addAll(
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            )
            .build()
    }

    /*
     * Die Mediensitzung übernimmt die verfügbaren Befehle aus dem Ereignis
     * onAvailableCommandsChanged und nicht aus getAvailableCommands(). Deshalb bekommt jeder Zuhörer
     * einen Stellvertreter, der in genau diesem Ereignis die Kapitel-Befehle ergänzt und alles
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
                arguments[0] = withChapterCommands(arguments[0] as Player.Commands)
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
