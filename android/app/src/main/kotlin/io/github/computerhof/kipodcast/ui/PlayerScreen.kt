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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.Chapter
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.Fold
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.PlayerLayout
import io.github.computerhof.kipodcast.core.Progress
import io.github.computerhof.kipodcast.core.SkipDirection
import io.github.computerhof.kipodcast.core.Transcript
import io.github.computerhof.kipodcast.playback.SleepTimer
import kotlin.math.roundToInt

/** Kleinstes Maß einer Taste der kompakten Ansicht (Breite); die Höhe ist [CompactButtonHeight]. */
private val CompactButtonMinWidth = 56.dp
private val CompactButtonHeight = 64.dp
private val CompactButtonGap = 4.dp

/**
 * Player-Bereich: Steuerung und dazu Kapitel, Mitlesen und Shownotes. Wie beides angeordnet ist,
 * bestimmt [layout]: übereinander, nebeneinander, um den Knick eines halb aufgeklappten Geräts
 * ([fold]) oder – im sehr kleinen Fenster – nur eines von beidem ([showDetails]).
 */
@Composable
fun PlayerScreen(
    viewModel: PodcastViewModel,
    layout: PlayerLayout,
    fold: Fold?,
    pane: Pane,
    onPaneChange: (Pane) -> Unit,
    showDetails: Boolean,
) {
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

    val isLatest = episode.id == episodes.firstOrNull()?.id
    val controls: @Composable () -> Unit = {
        Controls(viewModel, episode, isLatest, position, chapterIndex, isLoaded, player)
    }
    val detailsPane: @Composable (Modifier, Boolean) -> Unit = { modifier, tabs ->
        DetailsPane(viewModel, episode, details, chapterIndex, cue, pane, onPaneChange, modifier, showTabs = tabs)
    }

    when {
        layout == PlayerLayout.COMPACT ->
            if (showDetails) {
                detailsPane(Modifier.fillMaxSize(), false)
            } else {
                CompactControls(viewModel, episode, position, chapterIndex, isLoaded, player)
            }
        // Im Querformat auf dem Telefon: Steuerung links, Inhalte rechts.
        layout == PlayerLayout.SIDE_BY_SIDE -> Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
            detailsPane(Modifier.weight(1f), true)
        }
        layout == PlayerLayout.TABLETOP && fold != null ->
            Tabletop(fold, above = { modifier -> detailsPane(modifier, true) }, below = controls)
        else -> Column(Modifier.fillMaxSize()) {
            controls()
            detailsPane(Modifier.weight(1f), true)
        }
    }
}

/**
 * Flex-Modus (halb aufgeklappt, Knick waagerecht): Kapitel, Mitlesen und Shownotes stehen auf der
 * oberen Hälfte, die Steuerung auf der unteren. Der Knick ist in Fenster-Koordinaten angegeben;
 * deshalb wird gemessen, wo dieser Bereich im Fenster beginnt.
 */
@Composable
private fun Tabletop(fold: Fold, above: @Composable (Modifier) -> Unit, below: @Composable () -> Unit) {
    val density = LocalDensity.current
    var top by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { top = with(density) { it.positionInWindow().y.toDp().value } },
    ) {
        above(Modifier.height((fold.top - top).coerceAtLeast(0f).dp))
        Spacer(Modifier.height((fold.bottom - fold.top).coerceAtLeast(0f).dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { below() }
    }
}

@Composable
private fun EmptyState(loading: Boolean, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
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
            RoundButton(stringResource(R.string.action_prev_chapter), { viewModel.jumpChapter(SkipDirection.BACK) }) {
                Icon(painterResource(R.drawable.ic_skip_previous), contentDescription = null, modifier = Modifier.size(28.dp))
            }
            RoundButton(stringResource(R.string.action_back_30), { viewModel.skip(-PlaybackRules.SKIP_SECONDS) }) {
                Text("−30", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            PlayButton(isPlaying = isLoaded && player.isPlaying, isLoading = isLoaded && player.isLoading, onClick = viewModel::togglePlay)
            RoundButton(stringResource(R.string.action_forward_30), { viewModel.skip(PlaybackRules.SKIP_SECONDS) }) {
                Text("+30", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            RoundButton(stringResource(R.string.action_next_chapter), { viewModel.jumpChapter(SkipDirection.FORWARD) }) {
                Icon(painterResource(R.drawable.ic_skip_next), contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }

        Options(viewModel, player.speed)
    }
}

/**
 * Steuerung für sehr kleine Fenster (Außendisplay): Titel und laufendes Kapitel je einzeilig,
 * Zeitleiste, fünf große Tasten. Alles steht in einer Spalte, die sich schieben lässt, damit auch
 * bei großer Schrift nichts abgeschnitten wird.
 */
@Composable
private fun CompactControls(
    viewModel: PodcastViewModel,
    episode: Episode,
    position: Double,
    chapterIndex: Int,
    isLoaded: Boolean,
    player: PodcastViewModel.PlayerState,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            episode.displayTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val chapter = episode.chapters.getOrNull(chapterIndex)
        Text(
            if (chapter != null) {
                stringResource(R.string.chapter_position, chapterIndex + 1, episode.chapters.size, chapter.title)
            } else {
                stringResource(R.string.minutes_short, (episode.duration / 60).roundToInt())
            },
            style = MaterialTheme.typography.bodyMedium,
            color = Brand.AccentLight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Timeline(position, episode.duration, episode.chapters, onSeek = viewModel::moveTo)
        Spacer(Modifier.height(6.dp))
        CompactTransport(
            viewModel = viewModel,
            isPlaying = isLoaded && player.isPlaying,
            isLoading = isLoaded && player.isLoading,
        )
        Options(viewModel, player.speed)
    }
}

/**
 * Die fünf Tasten der kompakten Ansicht: Kapitel zurück, −30 s, Wiedergabe/Pause, +30 s, nächstes
 * Kapitel. Sie teilen sich die Breite; reicht sie nicht für fünf Tasten von mindestens
 * [CompactButtonMinWidth], stehen die 30-Sekunden-Tasten in einer zweiten Reihe.
 */
@Composable
private fun CompactTransport(viewModel: PodcastViewModel, isPlaying: Boolean, isLoading: Boolean) {
    val previous: @Composable (Modifier) -> Unit = { modifier ->
        CompactButton(stringResource(R.string.action_prev_chapter), { viewModel.jumpChapter(SkipDirection.BACK) }, modifier) {
            Icon(painterResource(R.drawable.ic_skip_previous), contentDescription = null, modifier = Modifier.size(30.dp))
        }
    }
    val back: @Composable (Modifier) -> Unit = { modifier ->
        CompactButton(stringResource(R.string.action_back_30), { viewModel.skip(-PlaybackRules.SKIP_SECONDS) }, modifier) {
            Text("−30", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
        }
    }
    val play: @Composable (Modifier) -> Unit = { modifier ->
        val label = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play)
        // Die Beschriftung hängt am Symbol; die Taste selbst bekommt keine zweite.
        CompactButton(null, viewModel::togglePlay, modifier, accent = true) {
            when {
                isLoading -> CircularProgressIndicator(Modifier.size(28.dp), color = Brand.OnAccent, strokeWidth = 3.dp)
                isPlaying -> Icon(
                    painterResource(R.drawable.ic_pause),
                    contentDescription = label,
                    tint = Brand.OnAccent,
                    modifier = Modifier.size(34.dp),
                )
                else -> Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = label,
                    tint = Brand.OnAccent,
                    modifier = Modifier.size(38.dp),
                )
            }
        }
    }
    val forward: @Composable (Modifier) -> Unit = { modifier ->
        CompactButton(stringResource(R.string.action_forward_30), { viewModel.skip(PlaybackRules.SKIP_SECONDS) }, modifier) {
            Text("+30", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
        }
    }
    val next: @Composable (Modifier) -> Unit = { modifier ->
        CompactButton(stringResource(R.string.action_next_chapter), { viewModel.jumpChapter(SkipDirection.FORWARD) }, modifier) {
            Icon(painterResource(R.drawable.ic_skip_next), contentDescription = null, modifier = Modifier.size(30.dp))
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gaps = Arrangement.spacedBy(CompactButtonGap)
        if (maxWidth >= CompactButtonMinWidth * 5 + CompactButtonGap * 4) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = gaps) {
                previous(Modifier.weight(1f))
                back(Modifier.weight(1f))
                play(Modifier.weight(1f))
                forward(Modifier.weight(1f))
                next(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = gaps) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gaps) {
                    previous(Modifier.weight(1f))
                    play(Modifier.weight(1f))
                    next(Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = gaps) {
                    back(Modifier.weight(1f))
                    forward(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Große, eckig-runde Taste der kompakten Ansicht; die ganze Fläche ist das Touch-Ziel. */
@Composable
private fun CompactButton(
    description: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .heightIn(min = CompactButtonHeight)
            .clip(RoundedCornerShape(20.dp))
            .background(if (accent) Brand.Accent else Brand.Button)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        content()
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
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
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
