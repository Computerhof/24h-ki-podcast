package io.github.computerhof.kipodcast.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.AppUpdate
import io.github.computerhof.kipodcast.update.UpdateState

/**
 * Hinweis-Karte über allen Bereichen: „Update bereit – installieren?“ oder, wenn das automatische
 * Laden abgeschaltet ist, „Version verfügbar“. Dazu die Erklärung zur einmaligen Freigabe.
 * Ohne [showCard] (sehr kleines Fenster) bleibt nur der Dialog; die Karte wäre dort zu groß.
 */
@Composable
fun UpdateBanner(viewModel: PodcastViewModel, showCard: Boolean = true) {
    val state by viewModel.update.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val dismissed by viewModel.dismissedUpdateVersion.collectAsStateWithLifecycle()

    // Zurück aus den Systemeinstellungen oder vom Installationsdialog: Stand neu bewerten.
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose { }
    }
    InstallPermissionDialog(viewModel)
    if (!showCard) return

    when (val current = state) {
        is UpdateState.Ready -> {
            val version = current.version.toString()
            if (version == dismissed) return
            UpdateCard(
                title = stringResource(R.string.update_ready_title, version),
                text = remember(current.notes) { AppUpdate.shortNotes(current.notes, maxLines = 3) },
                action = stringResource(R.string.update_action_install),
                onAction = viewModel::installUpdate,
                onLater = { viewModel.dismissUpdate(version) },
            )
        }
        is UpdateState.Available -> {
            val version = current.release.version.toString()
            // Mit automatischem Laden meldet sich die App erst, wenn die Version bereitliegt.
            if (settings.autoUpdate || version == dismissed) return
            UpdateCard(
                title = stringResource(R.string.update_state_available, version),
                text = remember(current.release.notes) { AppUpdate.shortNotes(current.release.notes, maxLines = 3) },
                action = stringResource(R.string.update_action_download),
                onAction = viewModel::downloadUpdate,
                onLater = { viewModel.dismissUpdate(version) },
            )
        }
        else -> Unit
    }
}

@Composable
private fun UpdateCard(title: String, text: String, action: String, onAction: () -> Unit, onLater: () -> Unit) {
    BrandCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (text.isNotEmpty()) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.Muted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onLater) { Text(stringResource(R.string.update_later), color = Brand.Muted) }
                TextButton(onClick = onAction) { Text(action) }
            }
        }
    }
}

/** Führt einmalig zu „Unbekannte Apps installieren“ für diese App; danach geht die Installation weiter. */
@Composable
private fun InstallPermissionDialog(viewModel: PodcastViewModel) {
    val show by viewModel.showInstallPermission.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (!show) return
    AlertDialog(
        onDismissRequest = viewModel::installPermissionDismissed,
        title = { Text(stringResource(R.string.update_permission_title)) },
        text = { Text(stringResource(R.string.update_permission_text)) },
        confirmButton = {
            TextButton(onClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.fromParts("package", context.packageName, null),
                )
                // Gelingt das Öffnen nicht, bleibt der Dialog stehen und kann geschlossen werden.
                runCatching { context.startActivity(intent) }
            }) {
                Text(stringResource(R.string.update_permission_open))
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::installPermissionDismissed) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        containerColor = Brand.Card,
    )
}

/** Abschnitt „App-Update“ in den Einstellungen: Stand, Schalter und Knöpfe. */
@Composable
fun UpdateSection(viewModel: PodcastViewModel) {
    val state by viewModel.update.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val installed = remember { AppContainer.versionName(context) }

    Section(stringResource(R.string.settings_update)) {
        val current = state
        Paragraph(
            when (current) {
                UpdateState.Idle -> stringResource(R.string.update_state_idle, installed)
                UpdateState.Unsupported -> stringResource(R.string.update_state_unsupported)
                UpdateState.Checking -> stringResource(R.string.update_state_checking)
                UpdateState.UpToDate -> stringResource(R.string.update_state_current, installed)
                is UpdateState.Available -> stringResource(
                    if (settings.autoUpdate) R.string.update_state_waiting_wifi else R.string.update_state_available,
                    current.release.version.toString(),
                )
                is UpdateState.Downloading ->
                    stringResource(R.string.update_state_downloading, current.version.toString(), current.percent)
                is UpdateState.Ready -> stringResource(R.string.update_state_ready, current.version.toString())
                is UpdateState.Installing -> stringResource(R.string.update_state_installing, current.version.toString())
                is UpdateState.Failed -> when (current.reason) {
                    UpdateState.Failed.Reason.CHECK -> stringResource(R.string.update_state_failed_check)
                    UpdateState.Failed.Reason.DOWNLOAD -> stringResource(R.string.update_state_failed_download)
                    UpdateState.Failed.Reason.VERIFY -> stringResource(R.string.update_state_failed_verify)
                    UpdateState.Failed.Reason.INSTALL ->
                        stringResource(R.string.update_state_failed_install, current.detail.ifEmpty { "–" })
                }
            },
        )
        val notes = when (current) {
            is UpdateState.Ready -> current.version.toString() to current.notes
            is UpdateState.Available -> current.release.version.toString() to current.release.notes
            else -> null
        }
        if (notes != null) {
            val short = remember(notes.second) { AppUpdate.shortNotes(notes.second, maxLines = 8) }
            if (short.isNotEmpty()) {
                Text(
                    stringResource(R.string.update_whats_new, notes.first),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Brand.Muted,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp),
                )
                Text(
                    short,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        if (current != UpdateState.Unsupported) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                when (current) {
                    is UpdateState.Ready ->
                        TextButton(onClick = viewModel::installUpdate) {
                            Text(stringResource(R.string.update_action_install))
                        }
                    is UpdateState.Available ->
                        TextButton(onClick = viewModel::downloadUpdate) {
                            Text(stringResource(R.string.update_action_download))
                        }
                    else -> Unit
                }
                val busy = current == UpdateState.Checking ||
                    current is UpdateState.Downloading ||
                    current is UpdateState.Installing
                TextButton(onClick = viewModel::checkForUpdate, enabled = !busy) {
                    Text(stringResource(R.string.settings_update_check))
                }
            }
            SwitchRow(
                stringResource(R.string.settings_update_auto),
                stringResource(R.string.settings_update_auto_desc),
                settings.autoUpdate,
                viewModel::setAutoUpdate,
            )
            Text(
                stringResource(R.string.update_key_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Brand.Muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}
