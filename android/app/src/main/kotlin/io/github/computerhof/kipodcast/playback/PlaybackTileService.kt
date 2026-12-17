package io.github.computerhof.kipodcast.playback

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.appContainer
import kotlinx.coroutines.launch

/**
 * Kachel in den Schnelleinstellungen: ein Tipper spielt weiter (die Folge im Player, sonst die
 * zuletzt gehörte, die nächste ungehörte oder die neueste) oder hält an. Die Kachel ist „aktiv“ –
 * ihr Stand wird nur gezeichnet, wenn der Wiedergabedienst eine Änderung meldet ([ExternalControls]).
 */
class PlaybackTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        render(appContainer.nowPlaying.value.isPlaying)
    }

    override fun onClick() {
        super.onClick()
        val container = appContainer
        val context = applicationContext
        // Sofort umstellen, damit der Tipper sichtbar ankommt; der Dienst meldet danach den echten Stand.
        render(!container.nowPlaying.value.isPlaying)
        // Der Auftrag läuft im Rahmen der App weiter, auch wenn das System die Kachel gleich wieder löst.
        container.scope.launch {
            PlaybackRemote.send(context, PlaybackService.COMMAND_TOGGLE)
            ExternalControls.refresh(context)
        }
    }

    private fun render(playing: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        tile.subtitle = getString(if (playing) R.string.tile_playing else R.string.tile_paused)
        tile.contentDescription = getString(if (playing) R.string.tile_action_pause else R.string.tile_action_play)
        tile.updateTile()
    }
}
