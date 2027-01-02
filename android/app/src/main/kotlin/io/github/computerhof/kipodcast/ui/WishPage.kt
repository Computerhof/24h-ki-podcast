package io.github.computerhof.kipodcast.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.AccessProblem
import io.github.computerhof.kipodcast.core.KeyRejection
import io.github.computerhof.kipodcast.core.MailboxProblem
import io.github.computerhof.kipodcast.data.KeyResult
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Seite von GitHub für einen neuen fein abgestuften Schlüssel; Name, Besitzer, Ablauf und Recht sind eingetragen.
 * Das Repository lässt sich nicht vorbelegen (GitHub Docs: „Managing your personal access tokens“).
 */
private const val NEW_KEY_URL = "https://github.com/settings/personal-access-tokens/new" +
    "?name=24h+KI+Podcast&target_name=Computerhof&expires_in=365&issues=write"

/** Themenwünsche: was „Mehr dazu“ tut, Schlüssel einrichten, prüfen und entfernen. */
@Composable
internal fun WishesPage(viewModel: PodcastViewModel) {
    val key by viewModel.wishKey.collectAsStateWithLifecycle()
    val book by viewModel.wishes.collectAsStateWithLifecycle()
    val test by viewModel.keyTest.collectAsStateWithLifecycle()
    var replace by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    // Ein alter Ausgang soll beim nächsten Öffnen der Seite nicht mehr dastehen.
    DisposableEffect(Unit) { onDispose { viewModel.keyTestSeen() } }
    LaunchedEffect(test) {
        if ((test as? PodcastViewModel.KeyTest.Finished)?.result == KeyResult.Saved) replace = false
    }

    SettingsCard {
        Paragraph(stringResource(R.string.wishes_text))
        Note(stringResource(R.string.wishes_privacy))
    }
    if (key.present) {
        Section(stringResource(R.string.wishes_key)) {
            val problem = book.access
            if (problem != null) Problem(stringResource(problem.text())) else Paragraph(stringResource(R.string.wishes_key_saved))
            Note(
                key.expires?.let { stringResource(R.string.wishes_key_expires, it.display()) }
                    ?: stringResource(R.string.wishes_key_expires_unknown),
            )
            if (!replace && problem == null) {
                LinkRow(stringResource(R.string.wishes_key_replace)) { replace = true }
            }
            LinkRow(stringResource(R.string.wishes_key_remove)) { confirmRemove = true }
        }
    }
    if (!key.present || replace || book.access != null) KeySetup(viewModel, test)

    if (!confirmRemove) return
    AlertDialog(
        onDismissRequest = { confirmRemove = false },
        title = { Text(stringResource(R.string.wishes_key_remove)) },
        text = { Text(stringResource(R.string.wishes_key_remove_confirm)) },
        confirmButton = {
            TextButton(onClick = {
                confirmRemove = false
                replace = false
                viewModel.removeWishKey()
            }) {
                Text(stringResource(R.string.action_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = { confirmRemove = false }) { Text(stringResource(R.string.action_cancel)) }
        },
        containerColor = Brand.Card,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeySetup(viewModel: PodcastViewModel, test: PodcastViewModel.KeyTest) {
    val uriHandler = LocalUriHandler.current
    // Bewusst nicht rememberSaveable: Der Schlüssel soll nicht im gesicherten Zustand der Oberfläche landen.
    val input = remember { TextFieldState() }
    val running = test == PodcastViewModel.KeyTest.Running
    Section(stringResource(R.string.wishes_setup)) {
        Paragraph(stringResource(R.string.wishes_setup_steps))
        OutlinedButton(
            onClick = { runCatching { uriHandler.openUri(NEW_KEY_URL) } },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Text(stringResource(R.string.wishes_open_github))
        }
        OutlinedSecureTextField(
            state = input,
            enabled = !running,
            label = { Text(stringResource(R.string.wishes_key_field)) },
            textObfuscationMode = TextObfuscationMode.Hidden,
            onKeyboardAction = { viewModel.testAndSaveKey(input.text.toString()) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Brand.Accent,
                unfocusedBorderColor = Brand.Line,
                cursorColor = Brand.Accent,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .semantics {
                    // Compose reicht Bedienungshilfen sonst den Klartext; sie sollen wie das Auge nur Punkte sehen.
                    editableText = AnnotatedString("•".repeat(input.text.length))
                    // Kein Angebot, den Schlüssel in einem Passwortmanager zu speichern.
                    contentDataType = ContentDataType.None
                },
        )
        val failure = (test as? PodcastViewModel.KeyTest.Finished)?.result?.text()
        if (failure != null) Problem(stringResource(failure))
        Button(
            onClick = { viewModel.testAndSaveKey(input.text.toString()) },
            enabled = !running,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Text(stringResource(if (running) R.string.wishes_testing else R.string.wishes_test_save))
        }
        Note(stringResource(R.string.wishes_key_safety))
    }
}

/** Fehlertext; der Screenreader liest ihn vor, sobald er erscheint. */
@Composable
private fun Problem(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@StringRes
private fun AccessProblem.text(): Int = when (this) {
    AccessProblem.UNAUTHORIZED -> R.string.wishes_problem_expired
    AccessProblem.FORBIDDEN -> R.string.wishes_problem_rights
    AccessProblem.UNREADABLE -> R.string.wishes_problem_unreadable
}

@StringRes
private fun KeyResult.text(): Int? = when (this) {
    KeyResult.Saved -> null
    KeyResult.NotStored -> R.string.wishes_result_not_stored
    is KeyResult.Rejected -> when (reason) {
        KeyRejection.EMPTY -> R.string.wishes_result_empty
        KeyRejection.CLASSIC -> R.string.wishes_result_classic
        KeyRejection.NOT_A_KEY -> R.string.wishes_result_no_key
        KeyRejection.MALFORMED -> R.string.wishes_result_malformed
    }
    is KeyResult.Failed -> when (problem) {
        MailboxProblem.UNAUTHORIZED -> R.string.wishes_problem_expired
        MailboxProblem.FORBIDDEN -> R.string.wishes_problem_rights
        MailboxProblem.TEMPORARY -> R.string.wishes_result_offline
        MailboxProblem.UNEXPECTED -> R.string.wishes_result_unexpected
    }
}

/** Kurzfassung für die Übersicht der Einstellungen. */
@Composable
internal fun wishesSummary(viewModel: PodcastViewModel): Pair<String, Boolean> {
    val key by viewModel.wishKey.collectAsStateWithLifecycle()
    val book by viewModel.wishes.collectAsStateWithLifecycle()
    val expires = key.expires
    return when {
        !key.present -> stringResource(R.string.wishes_summary_off) to false
        book.access != null -> stringResource(R.string.wishes_summary_problem) to true
        expires != null -> stringResource(R.string.wishes_summary_until, expires.display()) to false
        else -> stringResource(R.string.wishes_summary_on) to false
    }
}

@Composable
private fun LocalDate.display(): String =
    format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]))
