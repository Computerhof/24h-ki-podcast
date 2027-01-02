package io.github.computerhof.kipodcast.data

import android.content.Context
import io.github.computerhof.kipodcast.core.GitHubWishMailbox

/** Die veröffentlichte App spricht für Themenwünsche nur mit GitHub; das lässt sich nicht umstellen. */
@Suppress("UNUSED_PARAMETER")
internal fun wishEndpoint(context: Context): String = GitHubWishMailbox.API
