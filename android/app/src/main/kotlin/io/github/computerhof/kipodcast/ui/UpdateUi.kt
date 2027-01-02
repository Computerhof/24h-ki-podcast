package io.github.computerhof.kipodcast.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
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
import io.github.computerhof.kipodcast.core.AutoBlocker
import io.github.computerhof.kipodcast.core.AutoUpdate
import io.github.computerhof.kipodcast.core.InstallOutcome
import io.github.computerhof.kipodcast.core.InstallStatus
import io.github.computerhof.kipodcast.core.SemVer
import io.github.computerhof.kipodcast.core.UpdateFault
import io.github.computerhof.kipodcast.core.UpdateStatus
import io.github.computerhof.kipodcast.update.InstallConfirmation
import io.github.computerhof.kipodcast.update.InstallReport
import io.github.computerhof.kipodcast.update.UpdateState
import java.text.DateFormat
import java.util.Date

/**
 * Karte über allen Bereichen zum App-Update. Sie zeigt, in dieser Rangfolge: eine laufende
 * Installation (samt Rückfrage des Systems), den Ausgang der letzten Installation, „Update bereit –
 * installieren?“ oder – wenn das automatische Laden abgeschaltet ist – „Version verfügbar“.
 * Dazu gehören die Führung zur Erlaubnis „Unbekannte Apps installieren“ und das Öffnen der Rückfrage des Systems.
 *
 * Ohne [showHints] (sehr kleines Fenster) entfallen nur die beiden Hinweise auf eine neue Version.
 * Was nach einem Ja des Nutzers geschieht, ist immer zu sehen: Eine Installation endet nie stumm.
 */
@Composable
fun UpdateBanner(viewModel: PodcastViewModel, showHints: Boolean = true) {
    val state by viewModel.update.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val dismissed by viewModel.dismissedUpdateVersion.collectAsStateWithLifecycle()
    val report by viewModel.updateReport.collectAsStateWithLifecycle()
    val confirmation by viewModel.updateConfirmation.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Zurück aus den Systemeinstellungen oder vom Installationsdialog: Stand neu bewerten.
    LifecycleResumeEffect(viewModel) {
        viewModel.onResumed()
        onPauseOrDispose { viewModel.onPaused() }
    }
    InstallPermissionDialog(viewModel)
    AutoBlockerGuideDialog(viewModel)

    // Die Rückfrage des Systems öffnet sich einmal von selbst, sobald sie da und die App zu sehen
    // ist. Von hier aus (einem sichtbaren Fenster) ist das immer erlaubt.
    val pending = confirmation
    LaunchedEffect(pending) {
        if (pending != null && !pending.shown) {
            open(context, pending.intent)
            viewModel.updateConfirmationShown()
        }
    }

    val current = state
    val outcome = report
    when {
        current is UpdateState.Installing -> {
            val actions = mutableListOf(CardAction(stringResource(R.string.action_cancel), viewModel::cancelUpdateInstall))
            if (pending != null) {
                actions += CardAction(stringResource(R.string.update_action_confirm)) { open(context, pending.intent) }
            }
            UpdateCard(
                title = stringResource(R.string.update_state_installing, current.version.toString()),
                text = installingText(current, pending),
                actions = actions,
            )
        }
        outcome != null && outcome.success -> {
            // Samsung: einmal daran erinnern, den Auto Blocker wieder einzuschalten (bis „OK“).
            val remind = AutoBlocker.remindAfterInstall(success = true, samsung = viewModel.autoBlockerApplies)
            val actions = mutableListOf<CardAction>()
            var text = stringResource(R.string.update_installed_text, outcome.version.toString())
            if (remind) {
                text += "\n" + stringResource(R.string.update_ab_reminder)
                actions += CardAction(stringResource(R.string.update_ab_action)) {
                    viewModel.showAutoBlockerGuide(AutoBlockerGuide.TURN_ON)
                }
            }
            actions += CardAction(stringResource(R.string.update_action_ok), viewModel::dismissUpdateReport)
            UpdateCard(
                title = stringResource(R.string.update_installed_title, outcome.version.toString()),
                text = text,
                actions = actions,
                maxLines = if (remind) 6 else 3,
            )
        }
        outcome != null -> {
            val actions = mutableListOf(
                CardAction(stringResource(R.string.update_action_close), viewModel::dismissUpdateReport),
                CardAction(stringResource(R.string.update_action_browser)) { openInBrowser(context, viewModel.manualUpdateUrl) },
            )
            // Samsung: Steckt womöglich der Auto Blocker dahinter, zeigt die Karte den Weg zu ihm.
            val blocker = AutoBlocker.suspectedIn(outcome.status, viewModel.autoBlockerApplies)
            if (blocker && current is UpdateState.Ready) {
                actions += CardAction(stringResource(R.string.update_ab_action)) {
                    viewModel.showAutoBlockerGuide(AutoBlockerGuide.TURN_OFF)
                }
            }
            if (current is UpdateState.Ready) {
                actions += CardAction(stringResource(R.string.update_action_retry), viewModel::installUpdate)
            }
            val hint = if (blocker) "\n" + stringResource(R.string.update_ab_failed_hint) else ""
            UpdateCard(
                title = stringResource(R.string.update_failed_title, outcome.version.toString()),
                text = failureText(outcome) + hint,
                actions = actions,
                maxLines = if (blocker) 14 else 10,
            )
        }
        !showHints -> Unit
        current is UpdateState.Ready -> {
            val version = current.version.toString()
            if (version == dismissed) return
            UpdateCard(
                title = stringResource(R.string.update_ready_title, version),
                text = remember(current.notes) { AppUpdate.shortNotes(current.notes, maxLines = 3) },
                actions = listOf(
                    CardAction(stringResource(R.string.update_later)) { viewModel.dismissUpdate(version) },
                    CardAction(stringResource(R.string.update_action_install), viewModel::installUpdate),
                ),
            )
        }
        current is UpdateState.Available -> {
            val version = current.release.version.toString()
            // Mit automatischem Laden meldet sich die App erst, wenn die Version bereitliegt.
            if (settings.autoUpdate || version == dismissed) return
            UpdateCard(
                title = stringResource(R.string.update_state_available, version),
                text = remember(current.release.notes) { AppUpdate.shortNotes(current.release.notes, maxLines = 3) },
                actions = listOf(
                    CardAction(stringResource(R.string.update_later)) { viewModel.dismissUpdate(version) },
                    CardAction(stringResource(R.string.update_action_download), viewModel::downloadUpdate),
                ),
            )
        }
    }
}

/** Was gerade geschieht, während das System installiert oder auf den Nutzer wartet. */
@Composable
private fun installingText(state: UpdateState.Installing, confirmation: InstallConfirmation?): String = stringResource(
    when {
        !state.awaitingUser -> R.string.update_installing_text
        confirmation != null -> R.string.update_awaiting_text
        // Nach einem Neustart der App lässt sich die Rückfrage nicht wieder öffnen.
        else -> R.string.update_awaiting_lost_text
    },
)

/**
 * Warum das Update nicht installiert wurde: eine Erklärung in Worten, darunter Status und Meldung
 * des Systems im Wortlaut (für den Support) und der Ausweg über den Browser.
 */
@Composable
private fun failureText(report: InstallReport): String {
    val reason = stringResource(
        when (report.outcome) {
            InstallOutcome.ABORTED -> R.string.update_outcome_aborted
            InstallOutcome.BLOCKED -> R.string.update_outcome_blocked
            InstallOutcome.CONFLICT -> R.string.update_outcome_conflict
            InstallOutcome.INCOMPATIBLE -> R.string.update_outcome_incompatible
            InstallOutcome.INVALID -> R.string.update_outcome_invalid
            InstallOutcome.STORAGE -> R.string.update_outcome_storage
            InstallOutcome.TIMEOUT -> R.string.update_outcome_timeout
            InstallOutcome.NO_RESULT -> R.string.update_outcome_no_result
            InstallOutcome.NOT_STARTED -> R.string.update_outcome_not_started
            InstallOutcome.REJECTED -> R.string.update_outcome_rejected
            else -> R.string.update_outcome_failure
        },
    )
    val status = stringResource(R.string.update_outcome_status, InstallStatus.describe(report.status, report.message))
    return reason + "\n" + status + "\n" + stringResource(R.string.update_manual_hint)
}

/** Öffnet ein fremdes Fenster (Rückfrage des Systems, Browser). Gibt es keines dafür, geschieht nichts. */
private fun open(context: Context, intent: Intent) {
    runCatching { context.startActivity(intent) }
}

private fun openInBrowser(context: Context, url: String) = open(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))

private class CardAction(val label: String, val onClick: () -> Unit)

/** Karte mit Titel, Text und Knöpfen; der letzte Knopf ist der, der weiterführt. */
@Composable
private fun UpdateCard(title: String, text: String, actions: List<CardAction>, maxLines: Int = 3) {
    BrandCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (text.isNotEmpty()) {
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Brand.Muted,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Drei Knöpfe passen nicht auf jedes Fenster nebeneinander; dann lässt sich die Reihe schieben.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.End,
            ) {
                actions.forEachIndexed { index, action ->
                    TextButton(onClick = action.onClick) {
                        Text(action.label, color = if (index == actions.lastIndex) Color.Unspecified else Brand.Muted)
                    }
                }
            }
        }
    }
}

/**
 * Fehlt die Erlaubnis „Unbekannte Apps installieren“, öffnet sich die Systemeinstellung für genau diese App
 * direkt, mit einem kurzen Hinweis. Nach der Rückkehr geht die Installation von selbst weiter (das
 * entscheidet [PodcastViewModel.onResumed]). Der Dialog erscheint nur, wenn die Erlaubnis danach weiter fehlt
 * oder sich die Einstellung nicht öffnen ließ.
 */
@Composable
private fun InstallPermissionDialog(viewModel: PodcastViewModel) {
    val request by viewModel.settingsRequest.collectAsStateWithLifecycle()
    val show by viewModel.showInstallPermission.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(request) {
        val open = request ?: return@LaunchedEffect
        val (intent, toast) = when (open) {
            SettingsRequest.UnknownApps -> Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.fromParts("package", context.packageName, null),
            ).let { Pair(it, R.string.update_permission_toast) }
            is SettingsRequest.AutoBlocker -> Pair(
                open.intent,
                if (open.guide == AutoBlockerGuide.TURN_OFF) R.string.update_ab_toast_off else R.string.update_ab_toast_on,
            )
        }
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        // Der Hinweis steht über der Systemeinstellung; Text-Hinweise darf jede App dort zeigen.
        if (opened) Toast.makeText(context, toast, Toast.LENGTH_LONG).show()
        viewModel.settingsOpened(open, opened)
    }

    if (!show) return
    AlertDialog(
        onDismissRequest = viewModel::installPermissionDismissed,
        title = { Text(stringResource(R.string.update_permission_denied_title)) },
        // Schiebbar: Auf dem kleinen Außendisplay eines Klapp-Telefons passt der Text sonst nicht.
        text = {
            Text(
                // Samsung: Ist der Schalter ausgegraut, steckt der Auto Blocker dahinter.
                stringResource(
                    if (viewModel.autoBlockerApplies) R.string.update_permission_denied_text_samsung else R.string.update_permission_denied_text,
                ),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            Row {
                if (viewModel.autoBlockerApplies) {
                    TextButton(onClick = { viewModel.showAutoBlockerGuide(AutoBlockerGuide.TURN_OFF) }) {
                        Text(stringResource(R.string.update_ab_action))
                    }
                }
                TextButton(onClick = viewModel::openInstallPermissionSettings) {
                    Text(stringResource(R.string.update_permission_open))
                }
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
    val report by viewModel.updateReport.collectAsStateWithLifecycle()
    val attempt by viewModel.updateAttempt.collectAsStateWithLifecycle()
    val confirmation by viewModel.updateConfirmation.collectAsStateWithLifecycle()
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
                is UpdateState.Installing ->
                    stringResource(R.string.update_state_installing, current.version.toString()) + "\n" +
                        installingText(current, confirmation)
                is UpdateState.Failed -> when (current.reason) {
                    UpdateState.Failed.Reason.CHECK -> stringResource(R.string.update_state_failed_check)
                    UpdateState.Failed.Reason.DOWNLOAD -> stringResource(R.string.update_state_failed_download)
                    UpdateState.Failed.Reason.VERIFY -> stringResource(R.string.update_state_failed_verify)
                }
            },
        )
        UpdateLogLine(viewModel)
        // Ausgang der letzten Installation, solange er nicht geschlossen wurde – wie auf der Karte.
        val outcome = report
        if (outcome != null) {
            Paragraph(
                if (outcome.success) {
                    stringResource(R.string.update_installed_title, outcome.version.toString())
                } else {
                    stringResource(R.string.update_failed_title, outcome.version.toString()) + "\n" + failureText(outcome)
                },
            )
        }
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
                    is UpdateState.Installing ->
                        TextButton(onClick = viewModel::cancelUpdateInstall) {
                            Text(stringResource(R.string.action_cancel))
                        }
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
                stringResource(R.string.update_key_hint) + " " + stringResource(R.string.update_manual_hint),
                style = MaterialTheme.typography.bodySmall,
                color = Brand.Muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            // Für den Support: was das System zur letzten Installation gemeldet hat.
            val last = attempt
            val lastStatus = last?.status
            if (last != null && lastStatus != null) {
                Text(
                    stringResource(
                        R.string.update_last_attempt,
                        last.version.toString(),
                        InstallStatus.describe(lastStatus, last.message),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Brand.Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            // Samsung: welchen Weg zum Auto Blocker das Gerät bietet (zur Rückfrage vom Gerät).
            if (viewModel.autoBlockerApplies) {
                val link by viewModel.autoBlockerLink.collectAsStateWithLifecycle()
                Text(
                    autoBlockerSupportLine(link),
                    style = MaterialTheme.typography.bodySmall,
                    color = Brand.Muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { openInBrowser(context, viewModel.manualUpdateUrl) }) {
                    Text(stringResource(R.string.update_action_browser))
                }
            }
        }
    }
}

/** Eine Zeile: wann zuletzt gesucht wurde, mit welchem Ergebnis, und warum eine gefundene Version nicht geladen ist. */
@Composable
private fun UpdateLogLine(viewModel: PodcastViewModel) {
    val state by viewModel.update.collectAsStateWithLifecycle()
    val log by viewModel.updateLog.collectAsStateWithLifecycle()
    val network by viewModel.updateNetwork.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val installed = remember { SemVer.parse(AppContainer.versionName(context)) }
    // Was gerade läuft, steht schon darüber.
    if (installed == null || state == UpdateState.Unsupported || state == UpdateState.Checking) return
    if (state is UpdateState.Downloading || state is UpdateState.Installing) return

    val ready = (state as? UpdateState.Ready)?.version
    val result = when (val summary = AutoUpdate.summary(log, installed, ready, settings.autoUpdate, network)) {
        UpdateStatus.Never -> null
        UpdateStatus.UpToDate -> stringResource(R.string.update_log_current)
        is UpdateStatus.Loaded -> stringResource(R.string.update_log_loaded, summary.version.toString())
        is UpdateStatus.CheckFailed -> stringResource(R.string.update_log_check_failed, faultText(summary.fault))
        is UpdateStatus.LoadFailed ->
            stringResource(R.string.update_log_waiting, summary.version.toString(), faultText(summary.fault))
        is UpdateStatus.Waiting -> stringResource(
            R.string.update_log_waiting,
            summary.version.toString(),
            stringResource(
                when (summary.reason) {
                    UpdateStatus.Reason.SWITCHED_OFF -> R.string.update_log_off
                    UpdateStatus.Reason.OFFLINE -> R.string.update_log_offline
                    UpdateStatus.Reason.NO_WIFI -> R.string.update_log_no_wifi
                    UpdateStatus.Reason.METERED_WIFI -> R.string.update_log_metered
                    UpdateStatus.Reason.STARTING -> R.string.update_log_starting
                },
            ),
        )
    }
    val locale = LocalConfiguration.current.locales[0]
    Text(
        if (result == null) {
            stringResource(R.string.update_log_never)
        } else {
            val time = remember(log.attemptMs, locale) {
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(log.attemptMs))
            }
            stringResource(R.string.update_log, time, result)
        },
        style = MaterialTheme.typography.bodySmall,
        color = Brand.Muted,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

@Composable
private fun faultText(fault: UpdateFault): String = stringResource(
    when (fault) {
        UpdateFault.NETWORK -> R.string.update_fault_network
        UpdateFault.TLS -> R.string.update_fault_tls
        UpdateFault.LIMIT -> R.string.update_fault_limit
        UpdateFault.SERVER -> R.string.update_fault_server
        UpdateFault.REJECTED -> R.string.update_fault_rejected
    },
)
