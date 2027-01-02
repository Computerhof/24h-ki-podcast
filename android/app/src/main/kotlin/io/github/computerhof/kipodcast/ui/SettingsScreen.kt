package io.github.computerhof.kipodcast.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.SettingsPage
import io.github.computerhof.kipodcast.update.UpdateState

/**
 * Einstellungen: eine kurze Übersicht ([SettingsPage.HOME]) mit dem aktuellen Stand je Gruppe und darunter
 * eine Seite je Gruppe (siehe `SettingsPages.kt`). Welche Seite offen ist, hält [PodcastRoot]; dort steht
 * auch, wohin „Zurück“ führt. Auf dem Außendisplay gibt es kein „Mehr dazu“, also fehlt dort auch dessen
 * Gruppe ([offerWishes]); war die Seite beim Zuklappen offen, steht dort die Übersicht (`SettingsNavigation.shown`).
 */
@Composable
fun SettingsScreen(
    viewModel: PodcastViewModel,
    page: SettingsPage,
    onOpen: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    offerWishes: Boolean,
) {
    // Außerhalb der Fallunterscheidung: Nach „Zurück“ steht die Übersicht wieder an derselben Stelle.
    val homeScroll = rememberScrollState()
    if (page == SettingsPage.HOME) {
        val title = stringResource(R.string.tab_settings)
        Column(
            Modifier
                .fillMaxSize()
                .semantics { paneTitle = title }
                .verticalScroll(homeScroll)
                .padding(vertical = 16.dp),
        ) {
            SettingsHome(viewModel, onOpen, offerWishes)
        }
        return
    }
    key(page) {
        SubPage(stringResource(page.title()), onBack) {
            when (page) {
                SettingsPage.HOME -> Unit
                SettingsPage.DOWNLOADS -> DownloadsPage(viewModel)
                SettingsPage.EPISODES -> EpisodesPage(viewModel)
                SettingsPage.PLAYBACK -> PlaybackPage(viewModel)
                SettingsPage.WISHES -> WishesPage(viewModel)
                SettingsPage.APPEARANCE -> AppearancePage(viewModel)
                SettingsPage.UPDATE -> UpdateSection(viewModel)
                SettingsPage.ABOUT -> AboutPage()
            }
        }
    }
}

private fun SettingsPage.title(): Int = when (this) {
    SettingsPage.HOME -> R.string.tab_settings
    SettingsPage.DOWNLOADS -> R.string.settings_downloads
    SettingsPage.EPISODES -> R.string.settings_notifications
    SettingsPage.PLAYBACK -> R.string.settings_playback
    SettingsPage.WISHES -> R.string.settings_wishes
    SettingsPage.APPEARANCE -> R.string.settings_appearance
    SettingsPage.UPDATE -> R.string.settings_update
    SettingsPage.ABOUT -> R.string.settings_about
}

/** Unterseite: Kopfzeile mit „Zurück“ und Titel bleibt stehen, der Inhalt lässt sich schieben. */
@Composable
private fun SubPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().semantics { paneTitle = title }) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.option_back))
            }
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 4.dp).semantics { heading() },
            )
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 24.dp),
            content = content,
        )
    }
}

/** Übersicht: Häufiges oben, Diagnose und Verweise („Über die App“) unten. */
@Composable
private fun SettingsHome(viewModel: PodcastViewModel, onOpen: (SettingsPage) -> Unit, offerWishes: Boolean) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val canPost by rememberCanPost()
    val update = updateSummary(viewModel)
    SettingsCard {
        GroupRow(SettingsPage.DOWNLOADS, painterResource(R.drawable.ic_download), downloadsSummary(viewModel), onOpen)
        GroupRow(
            SettingsPage.EPISODES,
            rememberVectorPainter(Icons.Filled.Notifications),
            stringResource(
                if (settings.notifyNewEpisodes && canPost) R.string.settings_notify_on else R.string.settings_notify_off,
            ),
            onOpen,
        )
        GroupRow(
            SettingsPage.PLAYBACK,
            painterResource(R.drawable.ic_headphones),
            stringResource(if (settings.autoNext) R.string.auto_next_on else R.string.auto_next_off),
            onOpen,
        )
        if (offerWishes) {
            val (wishes, needsAction) = wishesSummary(viewModel)
            GroupRow(SettingsPage.WISHES, painterResource(R.drawable.ic_wish), wishes, onOpen, highlight = needsAction)
        }
        GroupRow(
            SettingsPage.APPEARANCE,
            painterResource(R.drawable.ic_palette),
            stringResource(
                if (settings.dynamicColors) R.string.settings_dynamic_colors else R.string.settings_site_colors,
            ) + " · " + remember { AppLanguage.current(context) }.label(),
            onOpen,
        )
        GroupRow(
            SettingsPage.UPDATE,
            painterResource(R.drawable.ic_system_update),
            update.text,
            onOpen,
            highlight = update.needsAction,
        )
        GroupRow(
            SettingsPage.ABOUT,
            rememberVectorPainter(Icons.Filled.Info),
            stringResource(R.string.settings_version, remember { AppContainer.versionName(context) }),
            onOpen,
        )
    }
}

/** Zeile der Übersicht: Symbol, Titel und der aktuelle Stand; [highlight] hebt hervor, dass dort etwas wartet. */
@Composable
private fun GroupRow(
    page: SettingsPage,
    icon: Painter,
    value: String,
    onOpen: (SettingsPage) -> Unit,
    highlight: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onOpen(page) }
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Brand.Accent, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(page.title()), style = MaterialTheme.typography.bodyLarge)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (highlight) Brand.Accent else Brand.Muted,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Brand.Muted)
    }
}

@Composable
private fun downloadsSummary(viewModel: PodcastViewModel): String {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloaded.collectAsStateWithLifecycle()
    val mode = stringResource(
        when {
            !settings.autoDownload -> R.string.settings_downloads_manual
            settings.wifiOnly -> R.string.settings_downloads_wifi
            else -> R.string.settings_downloads_any
        },
    )
    return mode + " · " + pluralStringResource(R.plurals.episodes_count, downloaded.size, downloaded.size)
}

/** Kurzfassung zum App-Update; mit [needsAction] wartet dort etwas auf den Nutzer. */
private class UpdateSummary(val text: String, val needsAction: Boolean)

@Composable
private fun updateSummary(viewModel: PodcastViewModel): UpdateSummary {
    val state by viewModel.update.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val report by viewModel.updateReport.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val installed = remember { AppContainer.versionName(context) }
    val failed = report?.takeIf { !it.success }
    if (failed != null && state !is UpdateState.Installing) {
        return UpdateSummary(stringResource(R.string.update_failed_title, failed.version.toString()), needsAction = true)
    }
    return when (val current = state) {
        UpdateState.Idle -> UpdateSummary(stringResource(R.string.update_state_idle, installed), false)
        UpdateState.Unsupported -> UpdateSummary(stringResource(R.string.update_state_unsupported), false)
        UpdateState.Checking -> UpdateSummary(stringResource(R.string.update_state_checking), false)
        UpdateState.UpToDate -> UpdateSummary(stringResource(R.string.update_state_current, installed), false)
        // Mit automatischem Laden wartet nicht der Nutzer, sondern die App auf das WLAN.
        is UpdateState.Available -> UpdateSummary(
            stringResource(
                if (settings.autoUpdate) R.string.update_state_waiting_wifi else R.string.update_state_available,
                current.release.version.toString(),
            ),
            !settings.autoUpdate,
        )
        is UpdateState.Downloading -> UpdateSummary(
            stringResource(R.string.update_state_downloading, current.version.toString(), current.percent),
            false,
        )
        is UpdateState.Ready ->
            UpdateSummary(stringResource(R.string.update_state_ready, current.version.toString()), true)
        is UpdateState.Installing ->
            UpdateSummary(stringResource(R.string.update_state_installing, current.version.toString()), true)
        is UpdateState.Failed -> UpdateSummary(
            stringResource(
                when (current.reason) {
                    UpdateState.Failed.Reason.CHECK -> R.string.update_state_failed_check
                    UpdateState.Failed.Reason.DOWNLOAD -> R.string.update_state_failed_download
                    UpdateState.Failed.Reason.VERIFY -> R.string.update_state_failed_verify
                },
            ),
            true,
        )
    }
}
