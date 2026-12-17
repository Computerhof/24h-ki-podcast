package io.github.computerhof.kipodcast.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.Archive
import io.github.computerhof.kipodcast.core.ArchiveFilter
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.PlayState
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.Progress
import io.github.computerhof.kipodcast.core.TextSearch
import kotlin.math.roundToInt

/** Archiv: Suche, Filter nach Hörstand, Monate zum Auf- und Zuklappen. */
@Composable
fun ArchiveScreen(viewModel: PodcastViewModel, onOpened: () -> Unit) {
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val searchIndex by viewModel.searchIndex.collectAsStateWithLifecycle()
    val downloaded by viewModel.downloaded.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloads.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ArchiveFilter.ALL) }
    // Der neueste Monat ist offen, ältere sind zu; hier steht, was der Nutzer umgeschaltet hat.
    var toggled by remember { mutableStateOf(emptySet<String>()) }

    val lookup = remember(progress) { { id: String -> progress[id] ?: Progress.NONE } }
    val archive = remember(episodes, searchIndex) { Archive(episodes, searchIndex) }
    val counts = remember(episodes, progress) { Archive.counts(episodes, lookup) }
    val tokens = remember(query) { TextSearch.tokens(query) }
    val filtered = remember(archive, filter, query, progress) { archive.filter(filter, query, lookup) }
    val groups = remember(filtered, progress) { Archive.groupByMonth(filtered, lookup) }
    val resume = remember(episodes, progress, player.loadedId) {
        Archive.resumeCandidate(episodes, player.loadedId, lookup)
    }
    val searching = tokens.isNotEmpty()
    val locale = LocalConfiguration.current.locales[0]

    LaunchedEffect(searching) { if (searching) viewModel.prepareSearch() }

    val open: (Episode) -> Unit = { episode ->
        viewModel.openEpisode(episode.id, play = true)
        onOpened()
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(R.string.archive_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.search_close))
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Brand.Accent,
                    unfocusedBorderColor = Brand.Line,
                    cursorColor = Brand.Accent,
                ),
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
        }
        item(key = "filters") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (choice in ArchiveFilter.entries) {
                    val label = stringResource(
                        when (choice) {
                            ArchiveFilter.ALL -> R.string.filter_all
                            ArchiveFilter.NEW -> R.string.filter_new
                            ArchiveFilter.STARTED -> R.string.filter_started
                            ArchiveFilter.DONE -> R.string.filter_done
                        },
                    )
                    Pill("$label ${counts.of(choice)}", filter == choice, { filter = choice })
                }
            }
        }
        item(key = "stats") {
            Text(
                if (searching) {
                    pluralStringResource(R.plurals.archive_hits, filtered.size, filtered.size)
                } else {
                    stringResource(
                        R.string.archive_stats,
                        counts.done,
                        counts.all,
                        formatHours(counts.heardSeconds),
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = Brand.Muted,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (!searching && filter == ArchiveFilter.ALL && resume != null) {
            item(key = "resume") {
                BrandCard(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                        .clickable { open(resume) },
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            stringResource(R.string.archive_resume),
                            color = Brand.Accent,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            stringResource(
                                R.string.archive_resume_at,
                                resume.displayTitle,
                                PlaybackRules.formatTime(lookup(resume.id).position),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty") {
                Text(
                    stringResource(if (episodes.isEmpty()) R.string.status_no_episodes else R.string.archive_empty),
                    color = Brand.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
            }
        }

        groups.forEachIndexed { groupIndex, group ->
            // Bei einer Suche sind alle Monate offen, damit kein Treffer versteckt bleibt.
            val expanded = searching || ((groupIndex == 0) != (group.key in toggled))
            item(key = "month:" + group.key) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !searching) {
                            toggled = if (group.key in toggled) toggled - group.key else toggled + group.key
                        }
                        .padding(start = 16.dp, end = 12.dp, top = 18.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        monthTitle(group.key, locale),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    val count = pluralStringResource(R.plurals.episodes_count, group.episodes.size, group.episodes.size)
                    Text(
                        if (group.unplayed > 0) {
                            stringResource(R.string.archive_month_counts, count, group.unplayed)
                        } else {
                            count
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Brand.Muted,
                    )
                    if (!searching) {
                        Icon(
                            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(
                                if (expanded) R.string.archive_collapse else R.string.archive_expand,
                            ),
                            tint = Brand.Muted,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
            if (expanded) {
                items(group.episodes, key = { it.id }) { episode ->
                    EpisodeRow(
                        episode = episode,
                        progress = lookup(episode.id),
                        isLoaded = episode.id == player.loadedId,
                        isDownloaded = episode.id in downloaded,
                        downloading = activeDownloads[episode.id],
                        snippet = if (searching) remember(archive, episode, tokens) { archive.snippet(episode, tokens) } else null,
                        onOpen = { open(episode) },
                        onSetDone = { viewModel.setDone(episode.id, it) },
                        onDownload = { viewModel.download(episode.id) },
                        onDeleteDownload = { viewModel.deleteDownload(episode.id) },
                    )
                }
            }
        }
    }
}

/** Gehörte Zeit als „6 h 12 min“ oder „45 min“. */
private fun formatHours(seconds: Double): String {
    val minutes = (seconds / 60).roundToInt()
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    progress: Progress,
    isLoaded: Boolean,
    isDownloaded: Boolean,
    downloading: Float?,
    snippet: TextSearch.Snippet?,
    onOpen: () -> Unit,
    onSetDone: (Boolean) -> Unit,
    onDownload: () -> Unit,
    onDeleteDownload: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val state = progress.state
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        episode.displayTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isLoaded) Brand.Accent else Brand.Foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        "  " + stringResource(R.string.minutes_short, (episode.duration / 60).roundToInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = Brand.Muted,
                        maxLines = 1,
                    )
                }
                Text(
                    episode.topics,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state == PlayState.DONE) Brand.Muted else Brand.Foreground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (snippet != null) {
                    Text(
                        buildAnnotatedString {
                            if (snippet.leadingEllipsis) append("… ")
                            val base = length
                            append(snippet.text)
                            for (range in snippet.highlights) {
                                addStyle(
                                    SpanStyle(color = Brand.AccentLight, fontWeight = FontWeight.SemiBold),
                                    base + range.first,
                                    base + range.last + 1,
                                )
                            }
                            if (snippet.trailingEllipsis) append(" …")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Brand.Muted,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                val stateBadge = when (state) {
                    PlayState.DONE -> stringResource(R.string.badge_done)
                    PlayState.STARTED ->
                        stringResource(R.string.badge_started, PlaybackRules.formatTime(progress.position))
                    PlayState.NEW -> stringResource(R.string.badge_new)
                }
                val downloadBadge = when {
                    downloading != null ->
                        stringResource(R.string.badge_downloading, (downloading * 100).roundToInt())
                    isDownloaded -> stringResource(R.string.badge_offline)
                    else -> null
                }
                Text(
                    listOfNotNull(stateBadge, downloadBadge).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = when (state) {
                        PlayState.DONE -> Brand.Done
                        PlayState.STARTED -> Brand.Accent
                        PlayState.NEW -> Brand.Muted
                    },
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, stringResource(R.string.action_more), tint = Brand.Muted)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (state == PlayState.DONE) R.string.action_mark_undone else R.string.action_mark_done,
                                ),
                            )
                        },
                        onClick = {
                            menu = false
                            onSetDone(state != PlayState.DONE)
                        },
                    )
                    if (isDownloaded) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete_download)) },
                            onClick = {
                                menu = false
                                onDeleteDownload()
                            },
                        )
                    } else if (downloading == null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_download)) },
                            onClick = {
                                menu = false
                                onDownload()
                            },
                        )
                    }
                }
            }
        }
        if (state == PlayState.STARTED) {
            LinearProgressIndicator(
                progress = { PlaybackRules.fraction(progress, episode.duration) },
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp).height(3.dp),
                color = Brand.Accent,
                trackColor = Brand.Line,
            )
        }
        HorizontalDivider(color = Brand.Line, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
    }
}
