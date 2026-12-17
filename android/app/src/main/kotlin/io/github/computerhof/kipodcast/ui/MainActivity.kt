package io.github.computerhof.kipodcast.ui

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val viewModel: PodcastViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // Nur beim ersten Start auswerten, nicht nach einer Drehung noch einmal.
        if (savedInstanceState == null) handle(intent)
        setContent {
            KiPodcastTheme {
                PodcastRoot(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent?.action != ACTION_OPEN_EPISODE) return
        val id = intent.getStringExtra(EXTRA_EPISODE_ID) ?: return
        viewModel.openEpisode(id, play = intent.getBooleanExtra(EXTRA_PLAY, false))
    }

    companion object {
        private const val ACTION_OPEN_EPISODE = "io.github.computerhof.kipodcast.OPEN_EPISODE"
        private const val EXTRA_EPISODE_ID = "episode_id"
        private const val EXTRA_PLAY = "play"

        /** Öffnet die App mit einer bestimmten Folge (Tippen auf die Benachrichtigung). */
        fun openEpisodeIntent(context: Context, episodeId: String, play: Boolean): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_EPISODE)
                .putExtra(EXTRA_EPISODE_ID, episodeId)
                .putExtra(EXTRA_PLAY, play)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
