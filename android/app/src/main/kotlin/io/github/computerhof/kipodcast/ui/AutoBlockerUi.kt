package io.github.computerhof.kipodcast.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.AutoBlockerTarget
import io.github.computerhof.kipodcast.update.AutoBlockerLink

/**
 * Kurze Anleitung zu Samsungs Auto Blocker (nur Samsung): ausschalten für das Update oder danach wieder
 * einschalten. Der Knopf öffnet den besten Weg, den das Gerät bietet (direkt → „Sicherheit und Datenschutz“ →
 * Einstellungen); die Schritte passen zu diesem Weg. Umschalten tut der Nutzer selbst.
 */
@Composable
fun AutoBlockerGuideDialog(viewModel: PodcastViewModel) {
    val guide by viewModel.autoBlockerGuide.collectAsStateWithLifecycle()
    val link by viewModel.autoBlockerLink.collectAsStateWithLifecycle()
    val current = guide ?: return
    val target = link?.target
    val off = current == AutoBlockerGuide.TURN_OFF
    val button = target?.let(::openLabel)
    val text = buildString {
        append(stringResource(if (off) R.string.update_ab_off_intro else R.string.update_ab_on_intro))
        append("\n\n")
        append(autoBlockerSteps(target, off))
        append("\n")
        append(stringResource(if (off) R.string.update_ab_off_outro else R.string.update_ab_on_outro))
    }
    AlertDialog(
        onDismissRequest = viewModel::autoBlockerGuideDismissed,
        title = { Text(stringResource(if (off) R.string.update_ab_off_title else R.string.update_ab_on_title)) },
        // Schiebbar: Auf dem kleinen Außendisplay eines Klapp-Telefons passt der Text sonst nicht.
        text = { Text(text, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = {
            // Ohne auflösbaren Weg bleibt nur die Anleitung in Worten.
            if (button != null) {
                TextButton(onClick = viewModel::openAutoBlocker) { Text(stringResource(button)) }
            }
        },
        dismissButton = {
            TextButton(onClick = viewModel::autoBlockerGuideDismissed) {
                Text(stringResource(if (off) R.string.action_cancel else R.string.update_action_close))
            }
        },
        containerColor = Brand.Card,
    )
}

/** Die Schritte für den gewählten Weg; ist er noch nicht bekannt, der Weg von Hand. */
@Composable
private fun autoBlockerSteps(target: AutoBlockerTarget?, off: Boolean): String {
    val verb = stringResource(if (off) R.string.update_ab_verb_off else R.string.update_ab_verb_on)
    val button = target?.let(::openLabel)?.let { stringResource(it) }.orEmpty()
    return when (target) {
        AutoBlockerTarget.DIRECT -> stringResource(R.string.update_ab_steps_direct, button, verb)
        AutoBlockerTarget.SECURITY -> stringResource(R.string.update_ab_steps_security, button, verb)
        AutoBlockerTarget.SETTINGS -> stringResource(R.string.update_ab_steps_settings, button, verb)
        AutoBlockerTarget.NONE, null -> stringResource(R.string.update_ab_steps_manual, verb)
    }
}

@StringRes
private fun openLabel(target: AutoBlockerTarget): Int? = when (target) {
    AutoBlockerTarget.DIRECT -> R.string.update_ab_open_direct
    AutoBlockerTarget.SECURITY -> R.string.update_ab_open_security
    AutoBlockerTarget.SETTINGS -> R.string.update_ab_open_settings
    AutoBlockerTarget.NONE -> null
}

/** Zeile für den Support unter „App-Update“: welchen Weg zum Auto Blocker das Gerät bietet. */
@Composable
fun autoBlockerSupportLine(link: AutoBlockerLink?): String {
    val way = when (link?.target) {
        null -> stringResource(R.string.update_ab_support_searching)
        AutoBlockerTarget.DIRECT -> stringResource(R.string.update_ab_support_direct, link.directName.orEmpty())
        AutoBlockerTarget.SECURITY -> stringResource(R.string.update_ab_support_security)
        AutoBlockerTarget.SETTINGS -> stringResource(R.string.update_ab_support_settings)
        AutoBlockerTarget.NONE -> stringResource(R.string.update_ab_support_none)
    }
    return stringResource(R.string.update_ab_support, way)
}
