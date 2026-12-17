package io.github.computerhof.kipodcast.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Rect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.Fold
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.PlayerLayout
import io.github.computerhof.kipodcast.core.WindowLayout
import kotlinx.coroutines.launch

enum class Screen { PLAYER, ARCHIVE, SETTINGS }

/**
 * Reiter der kompakten Ansicht (Außendisplay, sehr kleine Fenster). Dort hat neben der Steuerung
 * nichts Platz; Kapitel, Mitlesen und Shownotes sind deshalb eigene Reiter neben Archiv und
 * Einstellungen.
 */
private enum class CompactTab { PLAYER, CHAPTERS, TRANSCRIPT, NOTES, ARCHIVE, SETTINGS }

/**
 * Rahmen der App: drei Bereiche, Mini-Player und Hinweise. Die Aufteilung richtet sich nach der
 * tatsächlichen Fenstergröße ([WindowLayout]); [foldBounds] ist der waagerechte Knick eines halb
 * aufgeklappten Geräts in Fenster-Pixeln, sonst `null`.
 *
 * Der Zustand (Bereich, Reiter, Eingaben) steckt in `rememberSaveable` und im ViewModel. Er bleibt
 * deshalb erhalten, wenn das Gerät auf- oder zugeklappt wird; die Wiedergabe läuft ohnehin im Dienst.
 */
@Composable
fun PodcastRoot(viewModel: PodcastViewModel, foldBounds: Rect? = null) {
    var screen by rememberSaveable { mutableStateOf(Screen.PLAYER) }
    var pane by rememberSaveable { mutableStateOf(Pane.CHAPTERS) }
    // Nur für die kompakte Ansicht: Zeigt der Player-Bereich die Steuerung oder Kapitel/Mitlesen/Shownotes?
    var showDetails by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // Hält Sucheingaben und Blätterstand je Bereich, auch wenn man zwischendurch wechselt.
    val stateHolder = rememberSaveableStateHolder()
    val resources = LocalResources.current

    LaunchedEffect(viewModel, resources) {
        viewModel.messages.collect { message ->
            val text = resources.getString(message.text, *message.args.toTypedArray())
            launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(text)
            }
        }
    }

    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val loaded = episodes.firstOrNull { it.id == player.loadedId }

    val showPlayer: () -> Unit = {
        screen = Screen.PLAYER
        showDetails = false
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val fold = foldBounds?.let { with(density) { Fold(it.top.toDp().value, it.bottom.toDp().value) } }
        val layout = WindowLayout.playerLayout(maxWidth.value, maxHeight.value, fold)
        val compact = layout == PlayerLayout.COMPACT
        // Statusleiste, Navigationsleiste und Kamera-Ausschnitte (auch die des Außendisplays).
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)

        Scaffold(
            containerColor = Brand.Background,
            contentWindowInsets = bars,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                if (compact) {
                    val tab = when (screen) {
                        Screen.ARCHIVE -> CompactTab.ARCHIVE
                        Screen.SETTINGS -> CompactTab.SETTINGS
                        Screen.PLAYER -> when {
                            !showDetails -> CompactTab.PLAYER
                            pane == Pane.TRANSCRIPT -> CompactTab.TRANSCRIPT
                            pane == Pane.NOTES -> CompactTab.NOTES
                            else -> CompactTab.CHAPTERS
                        }
                    }
                    CompactTabs(
                        selected = tab,
                        onSelect = { target ->
                            when (target) {
                                CompactTab.PLAYER -> showPlayer()
                                CompactTab.ARCHIVE -> screen = Screen.ARCHIVE
                                CompactTab.SETTINGS -> screen = Screen.SETTINGS
                                CompactTab.CHAPTERS, CompactTab.TRANSCRIPT, CompactTab.NOTES -> {
                                    screen = Screen.PLAYER
                                    showDetails = true
                                    pane = when (target) {
                                        CompactTab.TRANSCRIPT -> Pane.TRANSCRIPT
                                        CompactTab.NOTES -> Pane.NOTES
                                        else -> Pane.CHAPTERS
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .background(Brand.Card)
                            .windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                    )
                }
            },
            bottomBar = {
                if (compact) {
                    // Die Steuerung füllt den Player-Reiter; in allen anderen bleibt sie als Leiste erreichbar.
                    if (loaded != null && (screen != Screen.PLAYER || showDetails)) {
                        MiniPlayer(
                            viewModel,
                            loaded,
                            player.isPlaying,
                            Modifier
                                .background(Brand.Card)
                                .windowInsetsPadding(bars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
                            onOpen = showPlayer,
                        )
                    }
                } else {
                    Column {
                        if (screen != Screen.PLAYER && loaded != null) {
                            MiniPlayer(
                                viewModel,
                                loaded,
                                player.isPlaying,
                                Modifier.windowInsetsPadding(bars.only(WindowInsetsSides.Horizontal)),
                                onOpen = showPlayer,
                            )
                        }
                        NavigationBar(
                            containerColor = Brand.Card,
                            windowInsets = bars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
                        ) {
                            NavItem(screen, Screen.PLAYER, stringResource(R.string.tab_player), { screen = it }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            }
                            NavItem(screen, Screen.ARCHIVE, stringResource(R.string.tab_archive), { screen = it }) {
                                Icon(Icons.Filled.Search, contentDescription = null)
                            }
                            NavItem(screen, Screen.SETTINGS, stringResource(R.string.tab_settings), { screen = it }) {
                                Icon(Icons.Filled.Settings, contentDescription = null)
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding(),
            ) {
                // Auf dem kleinen Fenster nähmen die Hinweis-Karten den ganzen Platz; sie erscheinen
                // wieder, sobald das Fenster groß genug ist. Eine laufende Installation und ihr Ausgang
                // sind dagegen immer zu sehen.
                if (!compact) NotificationPrompt(viewModel)
                UpdateBanner(viewModel, showHints = !compact)
                Box(Modifier.weight(1f)) {
                    stateHolder.SaveableStateProvider(screen) {
                        when (screen) {
                            Screen.PLAYER -> PlayerScreen(
                                viewModel = viewModel,
                                layout = layout,
                                fold = fold,
                                pane = pane,
                                onPaneChange = { pane = it },
                                showDetails = showDetails,
                            )
                            Screen.ARCHIVE -> ArchiveScreen(viewModel, onOpened = showPlayer)
                            Screen.SETTINGS -> SettingsScreen(viewModel)
                        }
                    }
                }
            }
        }
    }
}

/** Reiterleiste der kompakten Ansicht; sie lässt sich seitlich schieben und holt den gewählten Reiter ins Bild. */
@Composable
private fun CompactTabs(selected: CompactTab, onSelect: (CompactTab) -> Unit, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        listState.animateScrollToItem((selected.ordinal - 1).coerceAtLeast(0))
    }
    Column(modifier.fillMaxWidth()) {
        LazyRow(state = listState, contentPadding = PaddingValues(horizontal = 4.dp)) {
            items(CompactTab.entries) { tab ->
                val active = tab == selected
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) })
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(
                            when (tab) {
                                CompactTab.PLAYER -> R.string.tab_player
                                CompactTab.CHAPTERS -> R.string.pane_chapters
                                CompactTab.TRANSCRIPT -> R.string.pane_transcript
                                CompactTab.NOTES -> R.string.pane_notes
                                CompactTab.ARCHIVE -> R.string.tab_archive
                                CompactTab.SETTINGS -> R.string.tab_settings
                            },
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) Brand.Accent else Brand.Muted,
                        maxLines = 1,
                    )
                }
            }
        }
        HorizontalDivider(color = Brand.Line)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    current: Screen,
    target: Screen,
    label: String,
    onSelect: (Screen) -> Unit,
    icon: @Composable () -> Unit,
) {
    NavigationBarItem(
        selected = current == target,
        onClick = { onSelect(target) },
        icon = icon,
        label = { Text(label) },
        colors = NavigationBarItemDefaults.colors(
            selectedIconColor = Brand.OnAccent,
            selectedTextColor = Brand.Accent,
            indicatorColor = Brand.Accent,
            unselectedIconColor = Brand.Muted,
            unselectedTextColor = Brand.Muted,
        ),
    )
}

/** Schmale Leiste über der Navigation, solange man nicht im Player-Bereich ist. */
@Composable
private fun MiniPlayer(
    viewModel: PodcastViewModel,
    episode: Episode,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    val position by viewModel.positionSeconds.collectAsStateWithLifecycle()
    val chapter = episode.chapters.getOrNull(PlaybackRules.chapterIndex(episode.chapters, position))
    Column(modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { if (episode.duration > 0) (position / episode.duration).toFloat().coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = Brand.Accent,
            trackColor = Brand.Line,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    chapter?.title ?: episode.displayTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    episode.shortTitle + " · " + PlaybackRules.formatTime(position),
                    style = MaterialTheme.typography.bodySmall,
                    color = Brand.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { viewModel.skip(-PlaybackRules.SKIP_SECONDS) }) {
                Text("−30", color = Brand.Foreground)
            }
            IconButton(onClick = viewModel::togglePlay) {
                if (isPlaying) {
                    Icon(
                        painterResource(R.drawable.ic_pause),
                        contentDescription = stringResource(R.string.action_pause),
                        tint = Brand.Accent,
                        modifier = Modifier.size(30.dp),
                    )
                } else {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        tint = Brand.Accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            TextButton(onClick = { viewModel.skip(PlaybackRules.SKIP_SECONDS) }) {
                Text("+30", color = Brand.Foreground)
            }
        }
    }
}

/**
 * Fragt einmalig, ob neue Folgen gemeldet werden sollen. Erst nach „Erlauben“ erscheint die
 * Berechtigungsabfrage des Systems; „Nicht jetzt“ blendet die Frage dauerhaft aus.
 */
@Composable
private fun NotificationPrompt(viewModel: PodcastViewModel) {
    val show by viewModel.showNotificationPrompt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        viewModel.setNotifyNewEpisodes(allowed)
        viewModel.notificationPromptHandled()
    }
    if (!show || granted) return

    BrandCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.notif_prompt_title), fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(R.string.notif_prompt_text),
                style = MaterialTheme.typography.bodyMedium,
                color = Brand.Muted,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    viewModel.setNotifyNewEpisodes(false)
                    viewModel.notificationPromptHandled()
                }) {
                    Text(stringResource(R.string.notif_prompt_later), color = Brand.Muted)
                }
                TextButton(onClick = { request.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(stringResource(R.string.notif_prompt_allow))
                }
            }
        }
    }
}
