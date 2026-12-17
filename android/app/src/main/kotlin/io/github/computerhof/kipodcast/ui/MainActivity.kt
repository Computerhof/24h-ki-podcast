package io.github.computerhof.kipodcast.ui

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Das einzige Fenster der App. Es ist frei in der Größe (geteilter Bildschirm, Außendisplay eines
 * Klapp-Telefons) und an keine Ausrichtung gebunden; die Oberfläche richtet sich nach der Fenstergröße.
 */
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
        val tabletopFold = tabletopFold()
        setContent {
            val fold by tabletopFold.collectAsStateWithLifecycle(initialValue = null)
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            KiPodcastTheme(dynamicColors = settings.dynamicColors) {
                PodcastRoot(viewModel, fold)
            }
        }
    }

    /**
     * Flex-Modus: Lage des Knicks in Fenster-Pixeln, solange das Gerät halb aufgeklappt ist und der
     * Knick waagerecht verläuft (Klapp-Telefon steht aufgeklappt auf dem Tisch); sonst `null`.
     */
    private fun tabletopFold(): Flow<Rect?> =
        WindowInfoTracker.getOrCreate(this).windowLayoutInfo(this).map { info ->
            info.displayFeatures
                .filterIsInstance<FoldingFeature>()
                .firstOrNull {
                    it.state == FoldingFeature.State.HALF_OPENED &&
                        it.orientation == FoldingFeature.Orientation.HORIZONTAL
                }
                ?.bounds
        }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_OPEN_EPISODE -> {
                val id = intent.getStringExtra(EXTRA_EPISODE_ID) ?: return
                viewModel.openEpisode(id, play = intent.getBooleanExtra(EXTRA_PLAY, false))
            }
            // Kurzbefehle am App-Symbol.
            ACTION_PLAY_LATEST -> viewModel.playLatest()
            ACTION_CONTINUE -> viewModel.playFromSearch(null)
            // Tippen auf „Update bereit – installieren?“ ist das Ja des Nutzers.
            ACTION_INSTALL_UPDATE -> viewModel.installUpdate()
            // Sprachsuche: passende Folge spielen, ohne Suchtext dort weitermachen, wo man war.
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH ->
                viewModel.playFromSearch(intent.getStringExtra(SearchManager.QUERY))
        }
    }

    companion object {
        private const val ACTION_OPEN_EPISODE = "io.github.computerhof.kipodcast.OPEN_EPISODE"
        private const val ACTION_INSTALL_UPDATE = "io.github.computerhof.kipodcast.INSTALL_UPDATE"

        /** Kurzbefehle; die Namen sind Teil der angemeldeten Kurzbefehle und bleiben deshalb unverändert. */
        private const val ACTION_PLAY_LATEST = "io.github.computerhof.kipodcast.PLAY_LATEST"
        private const val ACTION_CONTINUE = "io.github.computerhof.kipodcast.CONTINUE"
        private const val EXTRA_EPISODE_ID = "episode_id"
        private const val EXTRA_PLAY = "play"

        /** Öffnet die App mit einer bestimmten Folge (Tippen auf die Benachrichtigung). */
        fun openEpisodeIntent(context: Context, episodeId: String, play: Boolean): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_OPEN_EPISODE)
                .putExtra(EXTRA_EPISODE_ID, episodeId)
                .putExtra(EXTRA_PLAY, play)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Öffnet die App, ohne etwas auszulösen (Tippen auf eine Meldung zum Update). */
        fun openIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Kurzbefehl „Neueste Folge“: öffnet die App und spielt die neueste Folge. */
        fun playLatestIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_PLAY_LATEST)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Kurzbefehl „Weiterhören“: öffnet die App und spielt dort weiter, wo man war. */
        fun continueIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_CONTINUE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Öffnet die App und beginnt die Installation des bereitliegenden Updates. */
        fun installUpdateIntent(context: Context): Intent =
            Intent(context, MainActivity::class.java)
                .setAction(ACTION_INSTALL_UPDATE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
