package io.github.computerhof.kipodcast.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.TopicWish
import io.github.computerhof.kipodcast.core.WishState
import io.github.computerhof.kipodcast.core.WishTap

/**
 * „Mehr dazu“ zum Kapitel [index]: wünscht eine Vertiefung, zeigt, was daraus wurde, und nimmt sie zurück. Ohne
 * brauchbaren Schlüssel führt der Knopf über [onSetup] zur Einrichtung. Für Intro und Ausblick gibt es ihn nicht.
 */
@Composable
fun WishButton(
    viewModel: PodcastViewModel,
    episode: Episode,
    index: Int,
    onSetup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wish = TopicWish.of(episode, index) ?: return
    val book by viewModel.wishes.collectAsStateWithLifecycle()
    val key by viewModel.wishKey.collectAsStateWithLifecycle()
    val state = book.state(wish)
    val tap = book.tap(wish, hasKey = key.present)
    val label = stringResource(state.label(checkKey = tap == WishTap.SETUP))
    val color = when (state) {
        WishState.NONE -> Brand.Foreground
        WishState.SENDING, WishState.WITHDRAWING -> Brand.Muted
        WishState.WISHED, WishState.PLANNED -> Brand.Accent
        WishState.DONE -> Brand.Done
        WishState.REJECTED, WishState.FAILED -> MaterialTheme.colorScheme.error
    }
    val description = stringResource(R.string.wish_description, label, episode.chapters[index].title)
    val shape = RoundedCornerShape(50)
    val action = Modifier.clickable(role = Role.Button) {
        if (tap == WishTap.SETUP) onSetup() else viewModel.tapWish(wish)
    }
    Surface(
        modifier = modifier
            .clip(shape)
            .then(if (tap == WishTap.NOTHING) Modifier else action)
            .semantics { contentDescription = description },
        color = Brand.Pill,
        contentColor = color,
        shape = shape,
        border = BorderStroke(1.dp, if (state == WishState.NONE) Brand.Line else color),
    ) {
        Row(
            Modifier.heightIn(min = 34.dp).padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_wish), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@StringRes
private fun WishState.label(checkKey: Boolean): Int = when (this) {
    WishState.NONE -> R.string.wish_more
    WishState.SENDING -> R.string.wish_sending
    WishState.WITHDRAWING -> R.string.wish_withdrawing
    WishState.WISHED -> R.string.wish_wished
    WishState.PLANNED -> R.string.wish_planned
    WishState.DONE -> R.string.wish_done
    WishState.REJECTED -> R.string.wish_rejected
    WishState.FAILED -> if (checkKey) R.string.wish_failed_key else R.string.wish_failed
}
