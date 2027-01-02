package io.github.computerhof.kipodcast.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.Chapter
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.Transcript

enum class Pane { CHAPTERS, TRANSCRIPT, NOTES }

/**
 * Inhalte zur Folge: Kapitel, Mitlesen und Shownotes. Welcher Teil zu sehen ist ([pane]), merkt sich
 * der Rahmen der App, damit die Wahl einen Wechsel der Fenstergröße übersteht. In der kompakten
 * Ansicht stehen die drei Teile schon in der Reiterleiste; dann entfällt die Auswahl hier ([showTabs]).
 * Ohne [onWishSetup] gibt es an den Kapiteln kein „Mehr dazu“ (kompakte Ansicht).
 */
@Composable
fun DetailsPane(
    viewModel: PodcastViewModel,
    episode: Episode,
    details: PodcastViewModel.DetailsState,
    chapterIndex: Int,
    cue: Int,
    pane: Pane,
    onPaneChange: (Pane) -> Unit,
    modifier: Modifier = Modifier,
    showTabs: Boolean = true,
    onWishSetup: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth()) {
        if (showTabs) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Pill(stringResource(R.string.pane_chapters), pane == Pane.CHAPTERS, { onPaneChange(Pane.CHAPTERS) })
                Pill(stringResource(R.string.pane_transcript), pane == Pane.TRANSCRIPT, { onPaneChange(Pane.TRANSCRIPT) })
                Pill(stringResource(R.string.pane_notes), pane == Pane.NOTES, { onPaneChange(Pane.NOTES) })
            }
            HorizontalDivider(color = Brand.Line)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (pane) {
                Pane.CHAPTERS -> ChapterList(episode.chapters, chapterIndex, viewModel::playFrom) { index ->
                    if (onWishSetup != null) {
                        WishButton(viewModel, episode, index, onWishSetup, Modifier.padding(top = 6.dp))
                    }
                }
                Pane.TRANSCRIPT -> WithDetails(details, episode.id, viewModel::retryDetails) { ready ->
                    TranscriptPane(ready.document, cue, viewModel::playFrom)
                }
                Pane.NOTES -> WithDetails(details, episode.id, viewModel::retryDetails) { ready ->
                    NotesPane(ready.details.notesHtml)
                }
            }
        }
    }
}

/** Zeigt [content], sobald Skript und Shownotes der Folge geladen sind; sonst Ladeanzeige oder Fehler. */
@Composable
private fun WithDetails(
    details: PodcastViewModel.DetailsState,
    episodeId: String,
    onRetry: () -> Unit,
    content: @Composable (PodcastViewModel.DetailsState.Ready) -> Unit,
) {
    when {
        details is PodcastViewModel.DetailsState.Ready && details.id == episodeId -> content(details)
        details is PodcastViewModel.DetailsState.Failed -> Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.details_failed), color = Brand.Muted, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Brand.Accent)
        }
    }
}

@Composable
private fun ChapterList(
    chapters: List<Chapter>,
    current: Int,
    onPlay: (Double) -> Unit,
    action: @Composable (Int) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp)) {
        itemsIndexed(chapters) { index, chapter ->
            val active = index == current
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(chapter.start) }
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    PlaybackRules.formatTime(chapter.start),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (active) Brand.Accent else Brand.Muted,
                    modifier = Modifier.width(52.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        chapter.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (active) Brand.AccentLight else Brand.Foreground,
                    )
                    action(index)
                }
            }
        }
    }
}

/**
 * Skript zum Mitlesen: Der gesprochene Satz ist hervorgehoben und die Liste läuft mit, bis man
 * selbst blättert. Ein Satz wird angetippt, um dorthin zu springen. Die Suche hebt Treffer hervor.
 */
@Composable
private fun TranscriptPane(document: Transcript.Document, cue: Int, onSeek: (Double) -> Unit) {
    if (document.rows.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.transcript_empty), color = Brand.Muted, textAlign = TextAlign.Center)
        }
        return
    }

    val listState = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var follow by remember { mutableStateOf(true) }
    var matchIndex by remember { mutableIntStateOf(0) }

    val matches = remember(document, query) { Transcript.search(document, query) }
    val matchByRow = remember(matches) { matches.associateBy { it.row } }
    val searching = searchOpen && query.isNotBlank()
    val activeRow = remember(document, cue) { document.rowOfCue(cue) }

    // Wer selbst blättert, will nicht zurückgeholt werden.
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) follow = false }

    LaunchedEffect(activeRow, follow, searching) {
        if (follow && !searching && activeRow >= 0) listState.showRow(activeRow)
    }
    LaunchedEffect(matches) {
        matchIndex = 0
        matches.firstOrNull()?.let { listState.showRow(it.row) }
    }

    fun step(delta: Int) {
        if (matches.isEmpty()) return
        matchIndex = (matchIndex + delta + matches.size) % matches.size
    }
    LaunchedEffect(matchIndex) {
        matches.getOrNull(matchIndex)?.let { listState.showRow(it.row) }
    }

    Column(Modifier.fillMaxSize()) {
        if (searchOpen) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.transcript_search_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { step(+1) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Brand.Accent,
                        unfocusedBorderColor = Brand.Line,
                        cursorColor = Brand.Accent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (matches.isEmpty()) "0" else "${matchIndex + 1}/${matches.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Brand.Muted,
                    modifier = Modifier.padding(start = 8.dp),
                )
                IconButton(onClick = { step(-1) }) {
                    Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.search_previous))
                }
                IconButton(onClick = { step(+1) }) {
                    Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.search_next))
                }
                IconButton(onClick = {
                    searchOpen = false
                    query = ""
                    follow = true
                }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.search_close))
                }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(
                        if (document.isSynced) R.string.transcript_hint_synced else R.string.transcript_hint_plain,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Brand.Muted,
                    modifier = Modifier.weight(1f),
                )
                if (document.isSynced && !follow) {
                    Pill(
                        stringResource(R.string.transcript_follow),
                        selected = true,
                        onClick = { follow = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                IconButton(onClick = { searchOpen = true }) {
                    Icon(Icons.Filled.Search, stringResource(R.string.transcript_search_hint))
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        ) {
            itemsIndexed(document.rows) { index, row ->
                when (row) {
                    is Transcript.Row.Heading -> Text(
                        row.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Brand.Accent,
                        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
                    )
                    is Transcript.Row.Paragraph -> ParagraphRow(
                        row = row,
                        activeCue = if (index == activeRow) cue else -1,
                        match = if (searching) matchByRow[index] else null,
                        isCurrentMatch = searching && matches.getOrNull(matchIndex)?.row == index,
                        onSeek = onSeek,
                    )
                }
            }
        }
    }
}

/** Holt die Zeile mit etwas Abstand nach oben ins Bild. */
private suspend fun LazyListState.showRow(row: Int) {
    animateScrollToItem(row, scrollOffset = -120)
}

// Bei jedem Gebrauch neu gelesen: Die Farben wechseln mit „Farben des Geräts“.
private val ActiveSentence get() = SpanStyle(color = Brand.AccentLight, background = Brand.Accent.copy(alpha = 0.14f))
private val SearchHit get() = SpanStyle(color = Brand.Foreground, background = Brand.Accent.copy(alpha = 0.35f))
private val CurrentSearchHit get() = SpanStyle(color = Brand.OnAccent, background = Brand.Accent)

@Composable
private fun ParagraphRow(
    row: Transcript.Row.Paragraph,
    activeCue: Int,
    match: Transcript.Match?,
    isCurrentMatch: Boolean,
    onSeek: (Double) -> Unit,
) {
    val text = remember(row, activeCue, match, isCurrentMatch, Brand.Accent) {
        buildAnnotatedString {
            append(row.text)
            if (activeCue >= 0) {
                row.parts.firstOrNull { it.cue == activeCue }?.let { part ->
                    addStyle(ActiveSentence, part.range.first, part.range.last + 1)
                }
            }
            match?.ranges?.forEach { range ->
                addStyle(if (isCurrentMatch) CurrentSearchHit else SearchHit, range.first, range.last + 1)
            }
        }
    }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        lineHeight = 25.sp,
        color = Brand.Foreground,
        onTextLayout = { layout = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .pointerInput(row) {
                detectTapGestures { point ->
                    val offset = layout?.getOffsetForPosition(point) ?: return@detectTapGestures
                    // Ein Tipp zwischen zwei Sätzen zählt zum Satz davor.
                    row.parts.lastOrNull { it.range.first <= offset }?.start?.let(onSeek)
                }
            },
    )
}

@Composable
private fun NotesPane(notesHtml: String) {
    val uriHandler = LocalUriHandler.current
    val text = remember(notesHtml, uriHandler) {
        AnnotatedString.fromHtml(
            notesHtml,
            linkStyles = TextLinkStyles(SpanStyle(color = Brand.AccentLight, textDecoration = TextDecoration.Underline)),
            // Die Shownotes kommen aus dem Netz: nur gewöhnliche Web-Links öffnen.
            linkInteractionListener = { link ->
                val url = (link as? LinkAnnotation.Url)?.url.orEmpty()
                if (url.startsWith("https://") || url.startsWith("http://")) {
                    runCatching { uriHandler.openUri(url) }
                }
            },
        )
    }
    if (text.isBlank()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.notes_empty), color = Brand.Muted, textAlign = TextAlign.Center)
        }
        return
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        lineHeight = 22.sp,
        color = Brand.Foreground,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
