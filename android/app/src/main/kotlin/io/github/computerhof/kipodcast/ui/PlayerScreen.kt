package io.github.computerhof.kipodcast.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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

/** Kleinstes Maß einer Taste der kompakten Ansicht: Breite [CompactButtonMinWidth], Höhe [CompactButtonHeight]. */
private val CompactButtonMinWidth = 56.dp
private val CompactButtonHeight = 64.dp

/** Höher werden die Tasten auch dann nicht, wenn das Fenster mehr Platz hätte. */
private val CompactButtonMaxHeight = 136.dp
private val CompactButtonGap = 6.dp

/** So viel breiter als die anderen Tasten ist die Wiedergabetaste, wenn die Breite es erlaubt. */
private const val WidePlayWeight = 1.25f
private val CompactPadding = 10.dp

/** Kennung des Kindes, das in [FlexColumn] die freie Höhe bekommt. */
private const val FlexSlot = "flex"

/**
 * Wie viel Höhe die kompakte Steuerung hat. Danach richtet sich, was wie groß gezeigt wird:
 * [ROOMY] Kapitel zweizeilig, Zeiten unter der Zeitleiste · [MEDIUM] Kapitel einzeilig (läuft durch,
 * wenn es zu lang ist) · [TIGHT] zusätzlich stehen die Zeiten neben der Zeitleiste.
 */
private enum class CompactRoom { ROOMY, MEDIUM, TIGHT }

/** Fassungen der Zeitleiste: normal, groß (Außendisplay) und groß mit den Zeiten links und rechts daneben. */
private enum class TimelineStyle { NORMAL, LARGE, INLINE }

/**
 * Gibt [onClick] mit einem kurzen, fühlbaren Tastendruck zurück ([strong] für die Wiedergabetaste).
 * Ob das Gerät dabei vibriert, bestimmt dessen Einstellung „Haptisches Feedback“.
 */
@Composable
private fun withHaptics(strong: Boolean = false, onClick: () -> Unit): () -> Unit {
    val view = LocalView.current
    return {
        view.performHapticFeedback(if (strong) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
        onClick()
    }
}

/**
 * Player-Bereich: Steuerung und dazu Kapitel, Mitlesen und Shownotes. Wie beides angeordnet ist,
 * bestimmt [layout]: übereinander, nebeneinander, um den Knick eines halb aufgeklappten Geräts
 * ([fold]) oder – im sehr kleinen Fenster – nur eines von beidem ([showDetails]). „Mehr dazu“ gibt es
 * überall außer im sehr kleinen Fenster; fehlt der Schlüssel, führt es über [onWishSetup] zur Einrichtung.
 */
@Composable
fun PlayerScreen(
    viewModel: PodcastViewModel,
    layout: PlayerLayout,
    fold: Fold?,
    pane: Pane,
    onPaneChange: (Pane) -> Unit,
    showDetails: Boolean,
    onWishSetup: () -> Unit,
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
        Controls(viewModel, episode, isLatest, position, chapterIndex, isLoaded, player, onWishSetup)
    }
    val detailsPane: @Composable (Modifier, Boolean) -> Unit = { modifier, tabs ->
        DetailsPane(
            viewModel, episode, details, chapterIndex, cue, pane, onPaneChange, modifier,
            showTabs = tabs,
            onWishSetup = onWishSetup.takeIf { layout != PlayerLayout.COMPACT },
        )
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
    onWishSetup: () -> Unit,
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

        Options(viewModel, player.speed) { WishButton(viewModel, episode, chapterIndex, onWishSetup) }
    }
}

/**
 * Steuerung für sehr kleine Fenster (Außendisplay). Sie füllt das Fenster: Titel, laufendes Kapitel
 * (bis zu zwei Zeilen), Zeitleiste, fünf große Tasten und vier Zusatztasten. Die fünf Tasten bekommen
 * die Höhe, die übrig bleibt. Reicht das Fenster nicht (große Schrift, sehr flaches Fenster), lässt
 * sich die Spalte schieben, statt dass etwas abgeschnitten wird.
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
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Reicht die Breite nicht für fünf Tasten nebeneinander, stehen sie in zwei Reihen.
        val twoRows = maxWidth - CompactPadding * 2 < CompactButtonMinWidth * 5 + CompactButtonGap * 4
        val rows = if (twoRows) 2 else 1
        val buttons = CompactButtonHeight * rows + CompactButtonGap * (rows - 1)
        // Höhe, die die Fassung neben den Tasten braucht: feste Maße plus Textzeilen, die mit der
        // Schriftgröße des Geräts wachsen (zweizeiliges Kapitel: 96 dp Text, einzeiliges: 72 dp).
        val text = LocalDensity.current.fontScale
        val room = when {
            maxHeight >= buttons + 122.dp + 96.dp * text -> CompactRoom.ROOMY
            maxHeight >= buttons + 122.dp + 72.dp * text -> CompactRoom.MEDIUM
            else -> CompactRoom.TIGHT
        }
        val tight = room == CompactRoom.TIGHT
        FlexColumn(
            flexMin = buttons,
            flexMax = CompactButtonMaxHeight * rows + CompactButtonGap * (rows - 1),
            gap = if (tight) 4.dp else 6.dp,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = CompactPadding, vertical = if (tight) 4.dp else 6.dp),
        ) {
            CompactHeader(episode, chapterIndex, room)
            Timeline(
                position,
                episode.duration,
                episode.chapters,
                onSeek = viewModel::moveTo,
                style = if (tight) TimelineStyle.INLINE else TimelineStyle.LARGE,
            )
            CompactTransport(
                viewModel = viewModel,
                isPlaying = isLoaded && player.isPlaying,
                isLoading = isLoaded && player.isLoading,
                twoRows = twoRows,
                modifier = Modifier.layoutId(FlexSlot),
            )
            CompactOptions(viewModel, player.speed)
        }
    }
}

/** Titel der Folge und laufendes Kapitel der kompakten Ansicht. */
@Composable
private fun CompactHeader(episode: Episode, chapterIndex: Int, room: CompactRoom) {
    val tight = room == CompactRoom.TIGHT
    Column {
        Text(
            episode.displayTitle,
            style = if (tight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val chapter = episode.chapters.getOrNull(chapterIndex)
        val line = if (chapter != null) {
            stringResource(R.string.chapter_position, chapterIndex + 1, episode.chapters.size, chapter.title)
        } else {
            stringResource(R.string.minutes_short, (episode.duration / 60).roundToInt())
        }
        if (room == CompactRoom.ROOMY) {
            // Immer zwei Zeilen hoch: So springen die Tasten nicht, wenn das Kapitel wechselt.
            Text(
                line,
                style = MaterialTheme.typography.bodyLarge,
                color = Brand.AccentLight,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            // Einzeilig; ein zu langer Titel läuft durch, statt abgeschnitten zu werden.
            Text(
                line,
                style = if (tight) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                color = Brand.AccentLight,
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2500),
            )
        }
    }
}

/**
 * Spalte der kompakten Ansicht. Das Kind mit der Kennung [FlexSlot] bekommt die Höhe, die die übrigen
 * frei lassen – mindestens [flexMin], höchstens [flexMax]. Bleibt dann noch Platz, wird er gleichmäßig
 * um die Kinder verteilt. Reicht die Höhe nicht, wird die Spalte höher als ihr Mindestmaß; in einem
 * schiebbaren Rahmen (dort ist die Höhe nach oben offen und das Fenster steht im Mindestmaß) lässt
 * sie sich dann schieben.
 */
@Composable
private fun FlexColumn(
    flexMin: Dp,
    flexMax: Dp,
    gap: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val width = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val flex = measurables.indexOfFirst { it.layoutId == FlexSlot }
        val placeables = arrayOfNulls<Placeable>(measurables.size)
        var used = gapPx * (measurables.size - 1).coerceAtLeast(0)
        measurables.forEachIndexed { index, measurable ->
            if (index != flex) {
                val placeable = measurable.measure(Constraints(minWidth = width, maxWidth = width))
                placeables[index] = placeable
                used += placeable.height
            }
        }
        val available = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
        if (flex >= 0) {
            val height = (available - used).coerceIn(flexMin.roundToPx(), flexMax.roundToPx())
            placeables[flex] = measurables[flex].measure(Constraints.fixed(width, height))
            used += height
        }
        val height = maxOf(used, constraints.minHeight)
        val extra = (height - used) / (measurables.size + 1)
        layout(width, height) {
            var y = extra
            for (placeable in placeables) {
                if (placeable == null) continue
                placeable.placeRelative(0, y)
                y += placeable.height + gapPx + extra
            }
        }
    }
}

/**
 * Die fünf Tasten der kompakten Ansicht: Kapitel zurück, −30 s, Wiedergabe/Pause, +30 s, nächstes
 * Kapitel. Sie teilen sich Breite und Höhe; mit [twoRows] stehen die 30-Sekunden-Tasten in einer
 * zweiten Reihe. Symbole und Schrift wachsen mit der Höhe der Tasten.
 */
@Composable
private fun CompactTransport(
    viewModel: PodcastViewModel,
    isPlaying: Boolean,
    isLoading: Boolean,
    twoRows: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val rowHeight = if (twoRows) (maxHeight - CompactButtonGap) / 2 else maxHeight
        val icon = (rowHeight * 0.42f).coerceIn(30.dp, 46.dp)
        val playIcon = (rowHeight * 0.5f).coerceIn(36.dp, 56.dp)
        val digits = (rowHeight.value * 0.24f).coerceIn(16f, 22f).sp

        val previous: @Composable (Modifier) -> Unit = { slot ->
            CompactButton(stringResource(R.string.action_prev_chapter), { viewModel.jumpChapter(SkipDirection.BACK) }, slot) {
                Icon(painterResource(R.drawable.ic_skip_previous), contentDescription = null, modifier = Modifier.size(icon))
            }
        }
        val back: @Composable (Modifier) -> Unit = { slot ->
            CompactButton(stringResource(R.string.action_back_30), { viewModel.skip(-PlaybackRules.SKIP_SECONDS) }, slot) {
                Text("−30", fontWeight = FontWeight.Bold, fontSize = digits, maxLines = 1)
            }
        }
        val play: @Composable (Modifier) -> Unit = { slot ->
            val label = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play)
            // Die Beschriftung hängt an der Taste, nicht am Symbol: So gilt sie für das ganze Touch-Ziel.
            CompactButton(label, viewModel::togglePlay, slot, accent = true) {
                when {
                    isLoading -> CircularProgressIndicator(Modifier.size(icon), color = Brand.OnAccent, strokeWidth = 3.dp)
                    isPlaying -> Icon(
                        painterResource(R.drawable.ic_pause),
                        contentDescription = null,
                        tint = Brand.OnAccent,
                        modifier = Modifier.size(playIcon * 0.9f),
                    )
                    else -> Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Brand.OnAccent,
                        modifier = Modifier.size(playIcon),
                    )
                }
            }
        }
        val forward: @Composable (Modifier) -> Unit = { slot ->
            CompactButton(stringResource(R.string.action_forward_30), { viewModel.skip(PlaybackRules.SKIP_SECONDS) }, slot) {
                Text("+30", fontWeight = FontWeight.Bold, fontSize = digits, maxLines = 1)
            }
        }
        val next: @Composable (Modifier) -> Unit = { slot ->
            CompactButton(stringResource(R.string.action_next_chapter), { viewModel.jumpChapter(SkipDirection.FORWARD) }, slot) {
                Icon(painterResource(R.drawable.ic_skip_next), contentDescription = null, modifier = Modifier.size(icon))
            }
        }

        val gaps = Arrangement.spacedBy(CompactButtonGap)
        if (twoRows) {
            Column(Modifier.fillMaxSize(), verticalArrangement = gaps) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = gaps) {
                    previous(Modifier.weight(1f))
                    play(Modifier.weight(1f))
                    next(Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = gaps) {
                    back(Modifier.weight(1f))
                    forward(Modifier.weight(1f))
                }
            }
        } else {
            // Die Wiedergabetaste ist die wichtigste und deshalb breiter – solange die anderen vier
            // dabei ihr Mindestmaß behalten.
            val wide = (maxWidth - CompactButtonGap * 4) / (4 + WidePlayWeight) >= CompactButtonMinWidth
            Row(Modifier.fillMaxSize(), horizontalArrangement = gaps) {
                previous(Modifier.weight(1f))
                back(Modifier.weight(1f))
                play(Modifier.weight(if (wide) WidePlayWeight else 1f))
                forward(Modifier.weight(1f))
                next(Modifier.weight(1f))
            }
        }
    }
}

/** Große, eckig-runde Taste der kompakten Ansicht; die ganze Fläche ist das Touch-Ziel. */
@Composable
private fun CompactButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(22.dp))
            .background(if (accent) Brand.Accent else Brand.Button)
            .clickable(role = Role.Button, onClick = withHaptics(strong = accent, onClick = onClick))
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Zeitleiste: ein durchgehender Balken, dessen gehörter Teil orange ist, mit den Kapitelgrenzen als
 * Kerben im Balken und einem runden Griff. Während des Ziehens zeigt die linke Zeit das Ziel.
 * [style] wählt die Fassung: Auf dem Außendisplay sind Balken, Griff und Zeiten größer; fehlt dort
 * die Höhe, stehen die Zeiten links und rechts neben dem Balken statt darunter.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Timeline(
    position: Double,
    duration: Double,
    chapters: List<Chapter>,
    onSeek: (Double) -> Unit,
    modifier: Modifier = Modifier,
    style: TimelineStyle = TimelineStyle.NORMAL,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val length = if (duration > 0) duration else 1.0
    val fraction = dragging ?: (position / length).toFloat().coerceIn(0f, 1f)
    val shown = fraction * length
    val large = style != TimelineStyle.NORMAL
    val elapsed = PlaybackRules.formatTime(shown)
    val remaining = "−" + PlaybackRules.formatTime(length - shown)
    val description = stringResource(R.string.timeline_description)

    val slider: @Composable (Modifier) -> Unit = { slot ->
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeek(it * length) }
                dragging = null
            },
            modifier = slot
                .height(if (style == TimelineStyle.LARGE) 44.dp else 40.dp)
                .semantics {
                    contentDescription = description
                    stateDescription = elapsed
                },
            thumb = {
                // Der dunkle Ring hebt den Griff vom Balken ab.
                Box(
                    Modifier
                        .size(if (large) 30.dp else 24.dp)
                        .background(Brand.Accent, CircleShape)
                        .border(3.dp, Brand.Background, CircleShape),
                )
            },
            track = { ChapterTrack(fraction, chapters, length, height = if (large) 12.dp else 8.dp) },
        )
    }

    if (style == TimelineStyle.INLINE) {
        Row(
            modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(elapsed, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            slider(Modifier.weight(1f))
            Text(remaining, style = MaterialTheme.typography.bodyMedium, color = Brand.Muted, maxLines = 1)
        }
    } else {
        Column(modifier.fillMaxWidth()) {
            slider(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val text = if (large) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium
                Text(elapsed, style = text, fontWeight = FontWeight.SemiBold)
                Text(remaining, style = text, color = Brand.Muted)
            }
        }
    }
}

/** Balken der Zeitleiste: gehörter Teil orange, Rest dunkel, Kapitelgrenzen als Kerben. */
@Composable
private fun ChapterTrack(fraction: Float, chapters: List<Chapter>, length: Double, height: Dp) {
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val outline = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(size.height / 2)))
        }
        clipPath(outline) {
            drawRect(Brand.Line)
            drawRect(Brand.Accent, size = Size(size.width * fraction, size.height))
            for (chapter in chapters.drop(1)) {
                val x = (chapter.start / length).toFloat().coerceIn(0f, 1f) * size.width
                drawLine(Brand.Background, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
        }
    }
}

@Composable
private fun RoundButton(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Brand.Button)
            .clickable(role = Role.Button, onClick = withHaptics(onClick = onClick))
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
            .clickable(onClickLabel = label, role = Role.Button, onClick = withHaptics(strong = true, onClick = onClick)),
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

/**
 * Zusatztasten der kompakten Ansicht: Tempo, Schlaf-Timer, „Danach“ und −10 s. Sie teilen sich die
 * Breite zu gleichen Teilen – nichts ragt über den Rand, nichts muss geschoben werden.
 */
@Composable
private fun CompactOptions(viewModel: PodcastViewModel, speed: Float) {
    val sleepTimer by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var speedMenu by remember { mutableStateOf(false) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CompactButtonGap)) {
        Box(Modifier.weight(1f)) {
            OptionTile(
                stringResource(R.string.option_speed),
                PlaybackRules.formatSpeed(speed),
                selected = speed != 1f,
                onClick = { speedMenu = true },
                modifier = Modifier.fillMaxWidth(),
            )
            SpeedMenu(speedMenu, speed, onPick = viewModel::setSpeed, onDismiss = { speedMenu = false })
        }
        OptionTile(
            stringResource(R.string.option_sleep),
            when (val timer = sleepTimer) {
                SleepTimer.Off -> stringResource(R.string.option_off)
                is SleepTimer.Minutes -> stringResource(R.string.minutes_short, timer.minutes)
                SleepTimer.ChapterEnd -> stringResource(R.string.option_sleep_chapter)
            },
            selected = sleepTimer != SleepTimer.Off,
            onClick = viewModel::cycleSleepTimer,
            modifier = Modifier.weight(1f),
        )
        OptionTile(
            stringResource(R.string.option_then),
            stringResource(if (settings.autoNext) R.string.option_then_next else R.string.option_then_stop),
            selected = settings.autoNext,
            onClick = viewModel::toggleAutoNext,
            modifier = Modifier.weight(1f),
        )
        OptionTile(
            stringResource(R.string.option_back),
            stringResource(R.string.action_back_10),
            selected = false,
            onClick = { viewModel.skip(-PlaybackRules.SHORT_BACK_SECONDS) },
            modifier = Modifier.weight(1f),
        )
    }
}

/** Zusatztaste mit kleiner Überschrift und dem Wert darunter; [selected] färbt Rand und Wert orange. */
@Composable
private fun OptionTile(caption: String, value: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(Brand.Pill)
            .border(1.dp, if (selected) Brand.Accent else Brand.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(caption, fontSize = 11.sp, lineHeight = 14.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) Brand.Accent else Brand.Foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Auswahl des Tempos; die gewählte Stufe ist orange. */
@Composable
private fun SpeedMenu(expanded: Boolean, speed: Float, onPick: (Float) -> Unit, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        for (choice in PlaybackRules.SPEEDS) {
            DropdownMenuItem(
                text = {
                    Text(
                        PlaybackRules.formatSpeed(choice),
                        color = if (choice == speed) Brand.Accent else Color.Unspecified,
                    )
                },
                onClick = {
                    onPick(choice)
                    onDismiss()
                },
            )
        }
    }
}

/**
 * Tempo, Schlaf-Timer, „Danach“, −10 s, „Von vorn“ und [wish] („Mehr dazu“ zum laufenden Kapitel); passen sie
 * nicht in eine Zeile, brechen sie um.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Options(viewModel: PodcastViewModel, speed: Float, wish: @Composable () -> Unit) {
    val sleepTimer by viewModel.sleepTimer.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var speedMenu by remember { mutableStateOf(false) }

    FlowRow(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box {
            Pill(
                stringResource(R.string.speed_label, PlaybackRules.formatSpeed(speed)),
                selected = speed != 1f,
                onClick = { speedMenu = true },
            )
            SpeedMenu(speedMenu, speed, onPick = viewModel::setSpeed, onDismiss = { speedMenu = false })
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
        wish()
    }
}
