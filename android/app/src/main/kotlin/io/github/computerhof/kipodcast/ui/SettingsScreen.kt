package io.github.computerhof.kipodcast.ui

import android.Manifest
import android.content.pm.PackageManager
import android.text.format.Formatter
import android.view.RoundedCorner
import android.view.WindowInsets
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.core.SyncRules
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.widget.PodcastWidget
import java.text.DateFormat
import java.util.Date

private const val WEB_PLAYER_URL = "https://computerhof.github.io/24h-ki-podcast/"
private const val SOURCE_URL = "https://github.com/Computerhof/24h-ki-podcast"

/** Einstellungen: Offline-Folgen, Benachrichtigung, Wiedergabe, Darstellung, Sprache, Android Auto, App-Update und Version. */
@Composable
fun SettingsScreen(viewModel: PodcastViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloaded.collectAsStateWithLifecycle()
    val refresh by viewModel.refresh.collectAsStateWithLifecycle()
    val lastCheckMs by viewModel.lastCheckMs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val locale = LocalConfiguration.current.locales[0]

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
    ) {
        Section(stringResource(R.string.settings_offline)) {
            SwitchRow(
                stringResource(R.string.settings_auto_download),
                stringResource(R.string.settings_auto_download_desc),
                settings.autoDownload,
                viewModel::setAutoDownload,
            )
            SwitchRow(
                stringResource(R.string.settings_wifi_only),
                stringResource(R.string.settings_wifi_only_desc),
                settings.wifiOnly,
                viewModel::setWifiOnly,
                enabled = settings.autoDownload,
            )
            Text(
                stringResource(R.string.settings_keep),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (choice in SyncRules.KEEP_CHOICES) {
                    Pill(
                        if (choice == 0) stringResource(R.string.settings_keep_all) else choice.toString(),
                        selected = settings.keepCount == choice,
                        onClick = { viewModel.setKeepCount(choice) },
                    )
                }
            }
            val bytes = remember(downloaded) { viewModel.downloadBytes() }
            var confirmDelete by remember { mutableStateOf(false) }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    pluralStringResource(
                        R.plurals.settings_storage,
                        downloaded.size,
                        downloaded.size,
                        Formatter.formatShortFileSize(context, bytes),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.Muted,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { confirmDelete = true }, enabled = downloaded.isNotEmpty()) {
                    Text(stringResource(R.string.settings_delete_all))
                }
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text(stringResource(R.string.settings_delete_all)) },
                    text = { Text(stringResource(R.string.settings_delete_all_confirm)) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmDelete = false
                            viewModel.deleteAllDownloads()
                        }) {
                            Text(stringResource(R.string.action_delete))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmDelete = false }) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    },
                    containerColor = Brand.Card,
                )
            }
        }

        Section(stringResource(R.string.settings_notifications)) {
            var granted by remember { mutableStateOf(Notifications.canPost(context)) }
            // Nach der Rückkehr aus den Systemeinstellungen neu nachsehen.
            LifecycleResumeEffect(Unit) {
                granted = Notifications.canPost(context)
                onPauseOrDispose { }
            }
            val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
                granted = allowed && Notifications.canPost(context)
                viewModel.setNotifyNewEpisodes(true)
                viewModel.notificationPromptHandled()
                // Abgelehnt: Das System fragt nicht noch einmal, also führt der Weg über die Einstellungen.
                if (!granted) runCatching { context.startActivity(Notifications.settingsIntent(context)) }
            }
            SwitchRow(
                stringResource(R.string.settings_notify),
                stringResource(R.string.settings_notify_desc),
                settings.notifyNewEpisodes && granted,
                { enabled ->
                    when {
                        !enabled -> viewModel.setNotifyNewEpisodes(false)
                        granted -> viewModel.setNotifyNewEpisodes(true)
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                            PackageManager.PERMISSION_GRANTED -> {
                            // Berechtigung da, aber im System abgeschaltet.
                            viewModel.setNotifyNewEpisodes(true)
                            runCatching { context.startActivity(Notifications.settingsIntent(context)) }
                        }
                        else -> request.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )
            val checking = refresh == PodcastViewModel.RefreshState.LOADING
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (lastCheckMs > 0) {
                        stringResource(
                            R.string.settings_last_check,
                            remember(lastCheckMs, locale) {
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
                                    .format(Date(lastCheckMs))
                            },
                        )
                    } else {
                        stringResource(R.string.settings_last_check_never)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.Muted,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { viewModel.refresh() }, enabled = !checking) {
                    Text(stringResource(if (checking) R.string.settings_checking else R.string.settings_check_now))
                }
            }
        }

        Section(stringResource(R.string.settings_playback)) {
            SwitchRow(
                stringResource(R.string.settings_auto_next),
                stringResource(R.string.settings_auto_next_desc),
                settings.autoNext,
                { viewModel.toggleAutoNext() },
            )
        }

        Section(stringResource(R.string.settings_appearance)) {
            SwitchRow(
                stringResource(R.string.settings_dynamic_colors),
                stringResource(R.string.settings_dynamic_colors_desc),
                settings.dynamicColors,
                viewModel::setDynamicColors,
            )
        }

        // Nicht jeder Startbildschirm nimmt ein Widget auf Wunsch der App auf; dann bleibt der Weg von Hand.
        Section(stringResource(R.string.settings_widget)) {
            Paragraph(stringResource(R.string.settings_widget_text))
            if (remember { PodcastWidget.canPin(context) }) {
                LinkRow(stringResource(R.string.settings_widget_add)) { PodcastWidget.requestPin(context) }
            }
        }

        Section(stringResource(R.string.settings_language)) {
            // Ändert sich die Sprache wirklich, baut das System die Oberfläche neu auf und liest den Stand neu.
            var language by remember { mutableStateOf(AppLanguage.current(context)) }
            Text(
                stringResource(R.string.settings_language_desc),
                style = MaterialTheme.typography.bodySmall,
                color = Brand.Muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (choice in AppLanguage.entries) {
                    Pill(
                        when (choice) {
                            // Die Namen der Sprachen stehen in der jeweiligen Sprache und werden nicht übersetzt.
                            AppLanguage.GERMAN -> "Deutsch"
                            AppLanguage.ENGLISH -> "English"
                            AppLanguage.SYSTEM -> stringResource(R.string.settings_language_system)
                        },
                        selected = language == choice,
                        onClick = {
                            if (language != choice) {
                                language = choice
                                AppLanguage.set(context, choice)
                            }
                        },
                    )
                }
            }
        }

        Section(stringResource(R.string.settings_auto)) {
            Paragraph(stringResource(R.string.settings_auto_text))
        }

        UpdateSection(viewModel)

        Section(stringResource(R.string.settings_about)) {
            Paragraph(
                stringResource(
                    R.string.settings_version,
                    remember { AppContainer.versionName(context) },
                ),
            )
            LinkRow(stringResource(R.string.settings_web_player)) { runCatching { uriHandler.openUri(WEB_PLAYER_URL) } }
            LinkRow(stringResource(R.string.settings_source)) { runCatching { uriHandler.openUri(SOURCE_URL) } }
            DisplayInfo()
            RemoteCommandInfo()
        }
    }
}

/**
 * Was die Mediensteuerung des Systems zuletzt geschickt hat (Medienkarte, Sperrbildschirm, Kopfhörer,
 * Auto) und wohin der Sprung führte – eine Zeile je Befehl, der neueste zuerst. Für Rückfragen, wenn
 * „Weiter“/„Zurück“ auf einem Gerät nicht das Erwartete tut: Steht hier nichts, kam der Tastendruck
 * gar nicht bei der App an.
 */
@Composable
private fun RemoteCommandInfo() {
    val context = LocalContext.current
    val commands by remember { context.appContainer.remoteCommands }.collectAsStateWithLifecycle()
    val lines = if (commands.isEmpty()) {
        stringResource(R.string.settings_remote_none)
    } else {
        commands.joinToString("\n") { it.line() }
    }
    Text(
        stringResource(R.string.settings_remote, lines),
        style = MaterialTheme.typography.bodySmall,
        color = Brand.Muted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

/**
 * Maße des Fensters, wie die App sie gerade sieht: Größe, vom System belegte Ränder (Leisten und
 * Kamera-Ausschnitte) und die Rundung der Display-Ecken. Für Rückfragen, wenn auf einem Gerät – etwa
 * dem Außendisplay eines Klapp-Telefons – etwas verdeckt oder abgeschnitten ist.
 */
@Composable
private fun DisplayInfo() {
    val root = LocalView.current.rootView
    val density = LocalDensity.current.density
    val insets = root.rootWindowInsets
    val edges = insets?.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
    val corner = listOf(
        RoundedCorner.POSITION_TOP_LEFT,
        RoundedCorner.POSITION_TOP_RIGHT,
        RoundedCorner.POSITION_BOTTOM_RIGHT,
        RoundedCorner.POSITION_BOTTOM_LEFT,
    ).maxOf { insets?.getRoundedCorner(it)?.radius ?: 0 }
    fun dp(pixels: Int) = (pixels / density).toInt()
    Text(
        stringResource(
            R.string.settings_display,
            dp(root.width),
            dp(root.height),
            root.width,
            root.height,
            dp(edges?.top ?: 0),
            dp(edges?.bottom ?: 0),
            dp(edges?.left ?: 0),
            dp(edges?.right ?: 0),
            dp(corner),
            insets?.displayCutout?.boundingRects?.size ?: 0,
        ),
        style = MaterialTheme.typography.bodySmall,
        color = Brand.Muted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = Brand.Accent,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 6.dp),
    )
    BrandCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(vertical = 8.dp), content = content)
    }
}

@Composable
fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) Brand.Foreground else Brand.Muted,
            )
            Text(description, style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Brand.OnAccent,
                checkedTrackColor = Brand.Accent,
                uncheckedThumbColor = Brand.Muted,
                uncheckedTrackColor = Brand.Pill,
                uncheckedBorderColor = Brand.Line,
            ),
        )
    }
}

@Composable
fun Paragraph(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = Brand.Foreground,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
fun LinkRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = Brand.AccentLight,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}
