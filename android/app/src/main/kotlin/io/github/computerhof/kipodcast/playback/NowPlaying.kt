package io.github.computerhof.kipodcast.playback

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import io.github.computerhof.kipodcast.widget.PodcastWidget

/**
 * Was der Wiedergabedienst gerade tut – für Bedienelemente außerhalb der App (Kachel in den
 * Schnelleinstellungen, Widget auf dem Startbildschirm). Solange der Dienst nicht läuft, gilt der Ausgangswert: nichts geladen, Pause.
 */
data class NowPlaying(
    val episodeId: String? = null,
    val isPlaying: Boolean = false,
    val chapter: Int = -1,
)

/** Bedienelemente außerhalb der App; sie zeichnen sich neu, sobald sich [NowPlaying] ändert. */
object ExternalControls {
    fun refresh(context: Context) {
        // Die Kachel ist „aktiv“: Das System fragt ihren Stand nur ab, wenn die App darum bittet.
        runCatching {
            TileService.requestListeningState(context, ComponentName(context, PlaybackTileService::class.java))
        }
        PodcastWidget.refresh(context)
    }
}
