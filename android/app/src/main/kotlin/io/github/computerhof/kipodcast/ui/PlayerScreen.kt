package io.github.computerhof.kipodcast.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.Chapter
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.Progress
import io.github.computerhof.kipodcast.core.Transcript
import io.github.computerhof.kipodcast.playback.SleepTimer
import kotlin.math.roundToInt

/** Player-Bereich: Steuerung oben, darunter Kapitel, Mitlesen und Shownotes. */
@Composable
fun PlayerScreen(viewModel: PodcastViewModel) {
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedId.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val refresh by viewModel.refresh.collectAsStateWithLifecycle()
    val details by viewModel.details.collectAsStateWithLifecycle()
    val livePosition by viewModel.positionSeconds.collectAsStateWithLifecycle()

    val episode = episodes.firstOrNull { it.id == selectedId }
    if (episode == null) {
        EmptyState(loading = refresh == PodcastViewModel.RefreshState.LOADING, onRetry = { viewModel.refresh() })
        return
    }

    val isLoaded = player.loadedId == episode.id
    // Solange die Folge nicht im Player liegt, zeigt die Zeitleiste die gemerkte Stelle.
    val position = if (isLoaded) {
        livePosition
    } else {
        PlaybackRules.resumePosition(progress[episode.id] ?: Progress.NONE, episode.duration)
    }
    val chapterIndex = PlaybackRules.chapterIndex(episode.chapters, position)
    val ready = (details as? PodcastViewModel.DetailsState.Ready)?.takeIf { it.id == episode.id }
    val cue = ready?.let { Transcript.cueIndexAt(it.document.cues, position) } ?: -1

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Im Querformat auf dem Telefon: Steuerung links, Inhalte rechts.
        val sideBySide = maxWidth > maxHeight && maxHeight < 560.dp
        if (sideBySide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Controls(viewModel, episode, episode.id == episodes.firstOrNull()?.id, position, chapterIndex, isLoaded, player)
                }
                DetailsPane(viewModel, episode, details, chapterIndex, cue, Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Controls(viewModel, episode, episode.id == episodes.firstOrNull()?.id, position, chapterIndex, isLoaded, player)
                DetailsPane(viewModel, episode, details, chapterIndex, cue, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EmptyState(loading: Boolean, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (loading) {
            CircularProgressIndicator(color = Brand.Accent)
        } else {
            Text(stringResource(R.string.status_no_episodes), color = Brand.Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
    }
}

@Composable
private fun Controls(
    viewModel: PodcastViewModel,
    episode: Episode,
    isLatest: Boolean,
    position: Double,
    chapterIndex: Int,
    isLoaded: Boolean,
    player: PodcastViewModel.PlayerState,
) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Text(
            stringResource(R.string.player_kicker),
            color = Brand.Accent,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.sp,
        )
        Text(
            episode.displayTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val meta = stringResource(R.string.player_meta, (episode.duration / 60).roundToInt(), episode.chapters.size)
        Text(
            if (isLatest) stringResource(R.string.player_meta_latest, meta) else meta,
            style = MaterialTheme.typography.bodySmall,
            color = Brand.Muted,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "▸ " + (episode.chapters.getOrNull(chapterIndex)?.title ?: ""),
            style = MaterialTheme.typography.bodyMedium,
            color = Brand.AccentLight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Timeline(position, episode.duration, episode.chapters, onSeek = viewModel::moveTo)

        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(stringResource(R.string.action_prev_chapter), { viewModel.jumpChapter(-1) }) {
                Icon(painterResource(R.drawable.ic_skip_previous), contentDescription = null, modifier = Modifier.size(28.dp))
            }
            RoundButton(stringResource(R.string.action_back_30), { viewModel.skip(-PlaybackRules.SKIP_SECONDS) }) {
                Text("−30", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            PlayButton(isPlaying = isLoaded && player.isPlaying, isLoading = isLoaded && player.isLoading, onClick = viewModel::togglePlay)
            RoundButton(stringResource(R.string.action_forward_30), { viewModel.skip(PlaybackRules.SKIP_SECONDS) }) {
                Text("+30", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            RoundButton(stringResource(R.string.action_next_chapter), { viewModel.jumpChapter(+1) }) {
                Icon(painterResource(R.drawable.ic_skip_next), contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }

        Options(viewModel, player.speed)
    }
}

/** Zeitleiste mit Kapitelmarken; während des Ziehens zeigt die linke Zeit das Ziel. */
@Composable
private fun Timeline(position: Double, duration: Double, chapters: List<Chapter>, onSeek: (Double) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val length = if (duration > 0) duration else 1.0
    val fraction = dragging ?: (position / length).toFloat().coerceIn(0f, 1f)
    val shown = fraction * length

    Slider(
        value = fraction,
        onValueChange = { dragging = it },
        onValueChangeFinished = {
            dragging?.let { onSeek(it * length) }
            dragging = null
        },
        colors = SliderDefaults.colors(
            thumbColor = Brand.Accent,
            activeTrackColor = Brand.Accent,
            inactiveTrackColor = Brand.Line,
        ),
        modifier = Modifier.fillMaxWidth().height(36.dp),
    )
    Canvas(Modifier.fillMaxWidth().height(4.dp).padding(horizontal = 10.dp)) {
        for (chapter in chapters.drop(1)) {
            val x = (chapter.start / length).toFloat().coerceIn(0f, 1f) * size.width
            drawLine(Brand.Muted, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(PlaybackRules.formatTime(shown), style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
        Text(
            "-" + PlaybackRules.formatTime(length - shown),
            style = MaterialTheme.typography.bodySmall,
            color = Brand.Muted,
        )
    }
}

@Composable
private fun RoundButton(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Brand.Button)
            .clickable(onClickLabel = description, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun PlayButton(isPlaying: Boolean, isLoading: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play)
    Box(
        Modifier
            .size(68.dp)
            .clip(CircleShape)
            .background(Brand.Accent)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoading -> CircularProgressIndicator(Modifier.size(30.dp), color = Brand.OnAccent, strokeWidth = 3.dp)
            isPlaying -> Icon(
                painterResource(R.drawable.ic_pause),
                contentDescription = label,
                tint = Brand.OnAccent,
                modifier = Modifier.size(36.dp),
            )
            else -> Icon(
                Icons.Filled.PlayArrow,
                contentDescription = label,
                tint = Brand.OnAccent,
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

/** −10 s, von vorn, Tempo, Schlaf-Timer und „Danach“. */
@Composable
private fun Options(viewModel: PodcastViewModel, speed: Float) {
    val sleepTimer by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var speedMenu by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            Pill(
                stringResource(R.string.speed_label, PlaybackRules.formatSpeed(speed)),
                selected = speed != 1f,
                onClick = { speedMenu = true },
            )
            DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                for (choice in PlaybackRules.SPEEDS) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                PlaybackRules.formatSpeed(choice),
                                color = if (choice == speed) Brand.Accent else Color.Unspecified,
                            )
                        },
                        onClick = {
                            viewModel.setSpeed(choice)
                            speedMenu = false
                        },
                    )
                }
            }
        }
        Pill(
            when (val timer = sleepTimer) {
                SleepTimer.Off -> stringResource(R.string.sleep_off)
                is SleepTimer.Minutes -> stringResource(R.string.sleep_minutes, timer.minutes)
                SleepTimer.ChapterEnd -> stringResource(R.string.sleep_chapter_end)
            },
            selected = sleepTimer != SleepTimer.Off,
            onClick = viewModel::cycleSleepTimer,
        )
        Pill(
            stringResource(if (settings.autoNext) R.string.auto_next_on else R.string.auto_next_off),
            selected = settings.autoNext,
            onClick = viewModel::toggleAutoNext,
        )
        Pill(stringResource(R.string.action_back_10), selected = false, onClick = { viewModel.skip(-PlaybackRules.SHORT_BACK_SECONDS) })
        Pill(stringResource(R.string.action_restart), selected = false, onClick = { viewModel.playFrom(0.0) })
    }
}
