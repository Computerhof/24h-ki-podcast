package io.github.computerhof.kipodcast.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.WidgetRules
import io.github.computerhof.kipodcast.core.WidgetState
import io.github.computerhof.kipodcast.playback.PlaybackRemote
import io.github.computerhof.kipodcast.playback.PlaybackService
import io.github.computerhof.kipodcast.ui.MainActivity
import kotlinx.coroutines.launch

/**
 * Widget für den Startbildschirm: Folge, laufendes Kapitel, Fortschritt und drei Tasten (Kapitel
 * zurück, Wiedergabe/Pause, nächstes Kapitel). Ein Tipper auf den Text öffnet die App.
 *
 * Was es zeigt, bestimmt [WidgetRules] aus Folgenliste, Hörstand und dem Stand des Wiedergabedienstes.
 * Die Tasten steuern nichts selbst: Sie schicken dem Dienst über [PlaybackRemote] einen Befehl.
 * Die Farben kommen vom Gerät (Material You).
 */
class PodcastWidget : GlanceAppWidget() {

    // Das Widget kennt seine genaue Größe: Ist es hoch genug, bekommt das Kapitel eine zweite Zeile.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = context.appContainer
        // Nach einem Kaltstart liegt die Folgenliste noch nicht im Speicher.
        container.repository.ensureLoaded()
        provideContent {
            val episodes by container.repository.episodes.collectAsState()
            val progress by container.progress.all.collectAsState()
            val now by container.nowPlaying.collectAsState()
            val state = WidgetRules.state(
                episodes = episodes,
                loadedId = now.episodeId,
                loadedChapter = now.chapter,
                lastPlayedId = container.settings.lastPlayedEpisodeId,
                progress = { progress[it] ?: container.progress.get(it) },
            )
            GlanceTheme {
                Content(state, isPlaying = now.isPlaying)
            }
        }
    }

    companion object {
        /** Zeichnet alle Widgets neu; der Wiedergabedienst und der Abgleich rufen das bei jeder Änderung. */
        fun refresh(context: Context) {
            val app = context.applicationContext
            app.appContainer.scope.launch {
                runCatching { PodcastWidget().updateAll(app) }
            }
        }

        /** Kann der Startbildschirm ein Widget auf Wunsch der App aufnehmen? */
        fun canPin(context: Context): Boolean =
            context.getSystemService(AppWidgetManager::class.java)?.isRequestPinAppWidgetSupported == true

        /** Bittet den Startbildschirm, das Widget aufzunehmen; er fragt den Nutzer selbst. */
        fun requestPin(context: Context): Boolean {
            val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
            val provider = ComponentName(context, PodcastWidgetReceiver::class.java)
            return runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
        }
    }
}

@Composable
private fun Content(state: WidgetState, isPlaying: Boolean) {
    val context = LocalContext.current
    val roomy = LocalSize.current.height >= RoomyHeight
    val episode = state.episode
    val title = episode?.displayTitle ?: context.getString(R.string.app_name)
    val chapter = episode?.chapters?.getOrNull(state.chapterIndex)
    val line = when {
        episode == null -> context.getString(R.string.widget_empty)
        chapter != null -> context.getString(
            R.string.chapter_position,
            state.chapterIndex + 1,
            episode.chapters.size,
            chapter.title,
        )
        else -> context.getString(R.string.minutes_short, (episode.duration / 60).toInt())
    }

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(MainActivity.openIntent(context))),
        ) {
            Text(
                title,
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                line,
                maxLines = if (roomy) 2 else 1,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            )
            Spacer(GlanceModifier.height(8.dp))
            LinearProgressIndicator(
                progress = state.fraction,
                modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                color = GlanceTheme.colors.primary,
                backgroundColor = GlanceTheme.colors.surfaceVariant,
            )
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SideButton(
                R.drawable.ic_skip_previous,
                context.getString(R.string.action_prev_chapter),
                PlaybackService.COMMAND_PREVIOUS_CHAPTER,
            )
            Spacer(GlanceModifier.width(16.dp))
            Box(
                modifier = GlanceModifier
                    .size(52.dp)
                    .background(GlanceTheme.colors.primary)
                    .cornerRadius(26.dp)
                    .clickable(command(PlaybackService.COMMAND_TOGGLE)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    provider = ImageProvider(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = context.getString(if (isPlaying) R.string.action_pause else R.string.action_play),
                    modifier = GlanceModifier.size(30.dp),
                    colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimary),
                )
            }
            Spacer(GlanceModifier.width(16.dp))
            SideButton(
                R.drawable.ic_skip_next,
                context.getString(R.string.action_next_chapter),
                PlaybackService.COMMAND_NEXT_CHAPTER,
            )
        }
    }
}

/** Ab dieser Höhe passt eine zweite Kapitelzeile über die Tasten. */
private val RoomyHeight = 150.dp

@Composable
private fun SideButton(icon: Int, description: String, name: String) {
    Box(
        modifier = GlanceModifier.size(48.dp).clickable(command(name)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = description,
            modifier = GlanceModifier.size(28.dp),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
        )
    }
}

private fun command(name: String) =
    actionRunCallback<WidgetCommand>(actionParametersOf(WidgetCommand.Name to name))

/** Tipper auf eine Taste des Widgets: schickt dem Wiedergabedienst den Befehl aus den Parametern. */
class WidgetCommand : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val name = parameters[Name] ?: return
        PlaybackRemote.send(context, name)
    }

    companion object {
        val Name = ActionParameters.Key<String>("command")
    }
}

/** Empfänger, über den das System das Widget anspricht; im Manifest angemeldet. */
class PodcastWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PodcastWidget()
}
