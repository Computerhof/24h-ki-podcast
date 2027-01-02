package io.github.computerhof.kipodcast.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Rect
import android.view.RoundedCorner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.Fold
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.PlayerLayout
import io.github.computerhof.kipodcast.core.SettingsNavigation
import io.github.computerhof.kipodcast.core.SettingsPage
import io.github.computerhof.kipodcast.core.WindowLayout
import kotlinx.coroutines.launch

enum class Screen { PLAYER, ARCHIVE, SETTINGS }

/**
 * Ansichten der kompakten Oberfläche (Außendisplay, sehr kleine Fenster). Dort hat neben der Steuerung
 * nichts Platz; Kapitel, Mitlesen und Shownotes sind deshalb eigene Ansichten neben Archiv und
 * Einstellungen. Gewechselt wird über die Symbolleiste am unteren Rand ([CompactNav]).
 */
private enum class CompactTab(val label: Int) {
    PLAYER(R.string.tab_player),
    CHAPTERS(R.string.pane_chapters),
    TRANSCRIPT(R.string.pane_transcript),
    NOTES(R.string.pane_notes),
    ARCHIVE(R.string.tab_archive),
    SETTINGS(R.string.tab_settings),
}

/** Höhe der Symbolleiste der kompakten Oberfläche. */
private val CompactNavHeight = 52.dp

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
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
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
    val showSettings: () -> Unit = {
        settingsPage = SettingsNavigation.onTabSelected(settingsPage, inSettings = screen == Screen.SETTINGS)
        screen = Screen.SETTINGS
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val fold = foldBounds?.let { with(density) { Fold(it.top.toDp().value, it.bottom.toDp().value) } }
        val layout = WindowLayout.playerLayout(maxWidth.value, maxHeight.value, fold)
        val compact = layout == PlayerLayout.COMPACT
        val shownPage = SettingsNavigation.shown(settingsPage, offersWishes = !compact)
        // Statusleiste, Navigationsleiste und Kamera-Ausschnitte (auch die des Außendisplays).
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)

        // „Zurück“ führt aus einer Seite der Einstellungen zur Übersicht, aus jeder anderen Ansicht zum Player.
        val goBack: () -> Unit = {
            val page = if (screen == Screen.SETTINGS) SettingsNavigation.back(shownPage) else null
            if (page != null) settingsPage = page else showPlayer()
        }

        // Erst vom Player aus verlässt „Zurück“ die App.
        BackHandler(enabled = screen != Screen.PLAYER || (compact && showDetails), onBack = goBack)

        Scaffold(
            containerColor = Brand.Background,
            contentWindowInsets = bars,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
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
                    Column(
                        Modifier
                            .background(Brand.Card)
                            .windowInsetsPadding(bars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)),
                    ) {
                        // Die Steuerung füllt die Player-Ansicht; in allen anderen bleibt sie als Leiste erreichbar.
                        if (loaded != null && tab != CompactTab.PLAYER) {
                            MiniPlayer(viewModel, loaded, player.isPlaying, onOpen = showPlayer)
                        } else {
                            HorizontalDivider(color = Brand.Line)
                        }
                        CompactNav(
                            selected = tab,
                            onSelect = { target ->
                                when (target) {
                                    CompactTab.PLAYER -> showPlayer()
                                    CompactTab.ARCHIVE -> screen = Screen.ARCHIVE
                                    CompactTab.SETTINGS -> showSettings()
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
                            modifier = Modifier.padding(horizontal = maxOf(8.dp, bottomCornerInset())),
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
                            NavItem(screen, Screen.SETTINGS, stringResource(R.string.tab_settings), { showSettings() }) {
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
                                onWishSetup = {
                                    settingsPage = SettingsPage.WISHES
                                    screen = Screen.SETTINGS
                                },
                            )
                            Screen.ARCHIVE -> ArchiveScreen(viewModel, onOpened = showPlayer)
                            Screen.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                page = shownPage,
                                onOpen = { settingsPage = it },
                                onBack = goBack,
                                offerWishes = !compact,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Symbolleiste der kompakten Oberfläche: sechs gleich breite Ziele am unteren Rand, alle auf einmal
 * im Bild und mit dem Daumen erreichbar. Die gewählte Ansicht ist orange und trägt ihren Namen; die
 * übrigen nennen ihn dem Screenreader.
 */
@Composable
private fun CompactNav(selected: CompactTab, onSelect: (CompactTab) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(CompactNavHeight)) {
        for (tab in CompactTab.entries) {
            val active = tab == selected
            val label = stringResource(tab.label)
            val tint = if (active) Brand.Accent else Brand.Muted
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(selected = active, role = Role.Tab, onClick = { onSelect(tab) })
                    .semantics { contentDescription = label },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val size = Modifier.size(if (active) 24.dp else 28.dp)
                when (tab) {
                    CompactTab.PLAYER -> Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = tint, modifier = size)
                    CompactTab.CHAPTERS -> Icon(painterResource(R.drawable.ic_chapters), contentDescription = null, tint = tint, modifier = size)
                    CompactTab.TRANSCRIPT -> Icon(painterResource(R.drawable.ic_transcript), contentDescription = null, tint = tint, modifier = size)
                    CompactTab.NOTES -> Icon(painterResource(R.drawable.ic_notes), contentDescription = null, tint = tint, modifier = size)
                    CompactTab.ARCHIVE -> Icon(Icons.Filled.Search, contentDescription = null, tint = tint, modifier = size)
                    CompactTab.SETTINGS -> Icon(Icons.Filled.Settings, contentDescription = null, tint = tint, modifier = size)
                }
                if (active) {
                    // Der Name darf breiter sein als sein Feld; die Nachbarn tragen dort keinen Text.
                    Text(
                        label,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Brand.Accent,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                        modifier = Modifier.wrapContentWidth(unbounded = true).clearAndSetSemantics { },
                    )
                }
            }
        }
    }
}

/**
 * Seitlicher Abstand, den abgerundete untere Display-Ecken in der untersten Zeile kosten: Eine Ecke
 * mit Radius r schneidet dort rund 0,3 r ab. Ohne Angabe des Geräts (oder wenn das Fenster nicht bis
 * zur Ecke reicht) ist er null.
 */
@Composable
private fun bottomCornerInset(): Dp {
    val insets = LocalView.current.rootWindowInsets ?: return 0.dp
    val radius = maxOf(
        insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0,
        insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0,
    )
    return with(LocalDensity.current) { (radius * 0.3f).toDp() }.coerceAtMost(20.dp)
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

/**
 * Schmale Leiste über der Navigation, solange man nicht im Player-Bereich ist. Sie zeigt und bedient die
 * geladene Folge [episode], auch wenn der Player-Bereich gerade eine andere zeigt.
 */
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
            TextButton(onClick = { viewModel.skip(-PlaybackRules.SKIP_SECONDS, episode.id) }) {
                Text("−30", color = Brand.Foreground)
            }
            IconButton(onClick = { viewModel.togglePlay(episode.id) }) {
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
            TextButton(onClick = { viewModel.skip(PlaybackRules.SKIP_SECONDS, episode.id) }) {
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
