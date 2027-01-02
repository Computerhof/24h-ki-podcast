package io.github.computerhof.kipodcast.ui

import android.Manifest
import android.content.pm.PackageManager
import android.text.format.Formatter
import android.view.RoundedCorner
import android.view.WindowInsets
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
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

/** Downloads: automatisch laden, nur im WLAN, wie viele bleiben, Speicherplatz. */
@Composable
internal fun DownloadsPage(viewModel: PodcastViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloaded.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }

    SettingsCard {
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
        ChoiceRow(
            choices = SyncRules.KEEP_CHOICES,
            current = settings.keepCount,
            label = { if (it == 0) stringResource(R.string.settings_keep_all) else it.toString() },
            onSelect = viewModel::setKeepCount,
        )
        val bytes = remember(downloaded) { viewModel.downloadBytes() }
        StatusRow(
            pluralStringResource(
                R.plurals.settings_storage,
                downloaded.size,
                downloaded.size,
                Formatter.formatShortFileSize(context, bytes),
            ),
            stringResource(R.string.settings_delete_all),
            enabled = downloaded.isNotEmpty(),
        ) { confirmDelete = true }
    }
    if (!confirmDelete) return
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

/** Darf die App gerade Benachrichtigungen zeigen? Wird nach der Rückkehr aus den Systemeinstellungen neu geprüft. */
@Composable
internal fun rememberCanPost(): MutableState<Boolean> {
    val context = LocalContext.current
    val granted = remember { mutableStateOf(Notifications.canPost(context)) }
    LifecycleResumeEffect(Unit) {
        granted.value = Notifications.canPost(context)
        onPauseOrDispose { }
    }
    return granted
}

/** Neue Folgen: Meldung an/aus, letzte Prüfung und „Jetzt prüfen“. */
@Composable
internal fun EpisodesPage(viewModel: PodcastViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val refresh by viewModel.refresh.collectAsStateWithLifecycle()
    val lastCheckMs by viewModel.lastCheckMs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var granted by rememberCanPost()
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed && Notifications.canPost(context)
        viewModel.setNotifyNewEpisodes(true)
        viewModel.notificationPromptHandled()
        // Abgelehnt: Das System fragt nicht noch einmal, also führt der Weg über die Einstellungen.
        if (!granted) runCatching { context.startActivity(Notifications.settingsIntent(context)) }
    }

    SettingsCard {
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
        StatusRow(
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
            stringResource(if (checking) R.string.settings_checking else R.string.settings_check_now),
            enabled = !checking,
        ) { viewModel.refresh() }
        Expandable(
            stringResource(R.string.settings_notify_when),
            stringResource(R.string.settings_notify_when_text),
        )
    }
}

/** Wiedergabe und Android Auto: was nach einer Folge läuft; Einrichtung und Tasten im Auto. */
@Composable
internal fun PlaybackPage(viewModel: PodcastViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    SettingsCard {
        SwitchRow(
            stringResource(R.string.settings_auto_next),
            stringResource(R.string.settings_auto_next_desc),
            settings.autoNext,
            { viewModel.toggleAutoNext() },
        )
    }
    Section(stringResource(R.string.settings_auto)) {
        Paragraph(stringResource(R.string.settings_auto_text))
        Expandable(
            stringResource(R.string.settings_auto_setup),
            stringResource(R.string.settings_auto_setup_text),
        )
        Expandable(
            stringResource(R.string.settings_auto_keys),
            stringResource(R.string.settings_auto_keys_text),
        )
    }
}

/** Die Namen der Sprachen stehen in der jeweiligen Sprache und werden nicht übersetzt. */
@Composable
internal fun AppLanguage.label(): String = when (this) {
    AppLanguage.GERMAN -> "Deutsch"
    AppLanguage.ENGLISH -> "English"
    AppLanguage.SYSTEM -> stringResource(R.string.settings_language_system)
}

/** Darstellung, Sprache und Widget. */
@Composable
internal fun AppearancePage(viewModel: PodcastViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsCard {
        SwitchRow(
            stringResource(R.string.settings_dynamic_colors),
            stringResource(R.string.settings_dynamic_colors_desc),
            settings.dynamicColors,
            viewModel::setDynamicColors,
        )
    }

    Section(stringResource(R.string.settings_language)) {
        // Ändert sich die Sprache wirklich, baut das System die Oberfläche neu auf und liest den Stand neu.
        var language by remember { mutableStateOf(AppLanguage.current(context)) }
        ChoiceRow(
            choices = AppLanguage.entries,
            current = language,
            label = { it.label() },
            onSelect = { choice ->
                if (language != choice) {
                    language = choice
                    AppLanguage.set(context, choice)
                }
            },
        )
        Note(stringResource(R.string.settings_language_desc))
    }

    Section(stringResource(R.string.settings_widget)) {
        Paragraph(stringResource(R.string.settings_widget_text))
        // Nicht jeder Startbildschirm nimmt ein Widget auf Wunsch der App auf; dann bleibt der Weg von Hand.
        if (remember { PodcastWidget.canPin(context) }) {
            LinkRow(stringResource(R.string.settings_widget_add)) { PodcastWidget.requestPin(context) }
            Expandable(
                stringResource(R.string.settings_widget_manual),
                stringResource(R.string.settings_widget_manual_text),
            )
        } else {
            Paragraph(stringResource(R.string.settings_widget_manual_text))
        }
    }
}

/** Über die App: Version, Verweise und die Diagnose für Rückfragen. */
@Composable
internal fun AboutPage() {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    SettingsCard {
        Paragraph(stringResource(R.string.settings_version, remember { AppContainer.versionName(context) }))
        LinkRow(stringResource(R.string.settings_web_player)) { runCatching { uriHandler.openUri(WEB_PLAYER_URL) } }
        LinkRow(stringResource(R.string.settings_source)) { runCatching { uriHandler.openUri(SOURCE_URL) } }
    }
    Section(stringResource(R.string.settings_diagnosis)) {
        Note(stringResource(R.string.settings_diagnosis_text))
        Expandable(stringResource(R.string.settings_remote_title), remoteCommandInfo())
        Expandable(stringResource(R.string.settings_display_title), displayInfo())
    }
}

/**
 * Was die Mediensteuerung des Systems zuletzt geschickt hat (Medienkarte, Sperrbildschirm, Kopfhörer,
 * Auto) und wohin der Sprung führte – eine Zeile je Befehl, der neueste zuerst. Für Rückfragen, wenn
 * „Weiter“/„Zurück“ auf einem Gerät nicht das Erwartete tut: Steht hier nichts, kam der Tastendruck
 * gar nicht bei der App an.
 */
@Composable
private fun remoteCommandInfo(): String {
    val context = LocalContext.current
    val commands by remember { context.appContainer.remoteCommands }.collectAsStateWithLifecycle()
    if (commands.isEmpty()) return stringResource(R.string.settings_remote_none)
    return stringResource(R.string.settings_remote, commands.joinToString("\n") { it.line() })
}

/**
 * Maße des Fensters, wie die App sie gerade sieht: Größe, vom System belegte Ränder (Leisten und
 * Kamera-Ausschnitte) und die Rundung der Display-Ecken. Für Rückfragen, wenn auf einem Gerät – etwa
 * dem Außendisplay eines Klapp-Telefons – etwas verdeckt oder abgeschnitten ist.
 */
@Composable
private fun displayInfo(): String {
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
    return stringResource(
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
    )
}

/** Stand in Worten mit einem Knopf daneben – oder darunter, wenn beides nicht in eine Zeile passt. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusRow(text: String, action: String, enabled: Boolean, onClick: () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = Brand.Muted,
            modifier = Modifier.padding(end = 8.dp).align(Alignment.CenterVertically),
        )
        TextButton(onClick = onClick, enabled = enabled) { Text(action) }
    }
}
