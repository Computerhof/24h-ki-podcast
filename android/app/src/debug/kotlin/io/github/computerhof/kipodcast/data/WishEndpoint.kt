package io.github.computerhof.kipodcast.data

import android.content.Context
import io.github.computerhof.kipodcast.core.GitHubWishMailbox
import java.io.File

/**
 * Nur in der Debug-APK: Liegt in den App-Daten die Datei `wish-test-endpoint` mit einer Adresse auf 127.0.0.1,
 * gehen Themenwünsche an diesen nachgebauten Server statt an GitHub (siehe ci/wish-test.sh).
 */
internal fun wishEndpoint(context: Context): String =
    runCatching { File(context.filesDir, "wish-test-endpoint").readText().trim() }.getOrNull()
        ?.takeIf(GitHubWishMailbox::isLoopback)
        ?: GitHubWishMailbox.API
