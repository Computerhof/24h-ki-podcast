package io.github.computerhof.kipodcast.playback

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.BrowseNode
import io.github.computerhof.kipodcast.core.ChapterNavigation
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.MediaIds
import io.github.computerhof.kipodcast.core.PlayState
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.Progress
import io.github.computerhof.kipodcast.data.EpisodeDownloads
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Baut aus Folgen und Ordnern die Einträge für Player, Sperrbildschirm und Android Auto. */
@UnstableApi
class MediaItemFactory(
    private val context: Context,
    private val downloads: EpisodeDownloads,
) {
    private val podcastName = context.getString(R.string.app_name)

    /** Das Cover als Ressourcen-Adresse; Android Auto und der Sperrbildschirm laden es von dort. */
    private val artworkUri: Uri = "android.resource://${context.packageName}/${R.drawable.cover}".toUri()

    private val artworkData: ByteArray? by lazy { readCover() }

    // Das Cover liegt als PNG im Drawable-Ordner; hier werden bewusst seine rohen Bytes gelesen.
    @SuppressLint("ResourceType")
    private fun readCover(): ByteArray? =
        runCatching { context.resources.openRawResource(R.drawable.cover).use { it.readBytes() } }.getOrNull()

    /**
     * Abspielbarer Eintrag für den Player. Bevorzugt die heruntergeladene Datei, sonst die
     * Adresse aus `audio`. Der MIME-Typ wird gesetzt, weil ältere Folgen über GitHub-Releases als
     * `application/octet-stream` ausgeliefert werden.
     */
    fun playable(episode: Episode, chapterIndex: Int): MediaItem {
        val local = downloads.file(episode.id)
        val uri = if (local != null) Uri.fromFile(local) else episode.audio.toUri()
        return MediaItem.Builder()
            .setMediaId(MediaIds.episode(episode.id))
            .setUri(uri)
            .setMimeType(MimeTypes.AUDIO_MPEG)
            .setMediaMetadata(nowPlaying(episode, chapterIndex))
            .build()
    }

    /**
     * Anzeige in Medienkarte, Sperrbildschirm und Auto: Titel = Kapitel, darunter die
     * Kapitelmarke samt Datum („Kapitel 3/7 · Donnerstag, 17.12.2026“). Ohne Kapitel stehen dort
     * Podcast und Datum.
     *
     * Dieselben drei Zeilen stehen zusätzlich in den Anzeige-Feldern (Anzeigetitel, Untertitel,
     * Beschreibung): Oberflächen, die nur diese lesen, zeigen so dasselbe wie die, die Titel,
     * Interpret und Album lesen.
     */
    fun nowPlaying(episode: Episode, chapterIndex: Int): MediaMetadata {
        val chapter = episode.chapters.getOrNull(chapterIndex)
        val subtitle = if (chapter != null && ChapterNavigation.hasChapters(episode.chapters)) {
            context.getString(R.string.chapter_position, chapterIndex + 1, episode.chapters.size, episode.displayTitle)
        } else {
            "$podcastName · ${episode.displayTitle}"
        }
        val title = chapter?.title?.ifBlank { null } ?: episode.displayTitle
        return MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(subtitle)
            .setAlbumTitle(podcastName)
            .setDisplayTitle(title)
            .setSubtitle(subtitle)
            .setDescription(podcastName)
            .setTrackNumber(chapterIndex + 1)
            .setTotalTrackCount(episode.chapters.size)
            .setDurationMs(episode.durationMs.takeIf { it > 0 })
            .setArtworkUri(artworkUri)
            .setArtworkData(artworkData, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()
    }

    /** Wurzel des Browse-Baums. */
    fun root(): MediaItem = folder(MediaIds.ROOT, podcastName, null, MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    /** Eintrag im Browse-Baum (ohne Audio-Adresse; die wird erst beim Abspielen ergänzt). */
    fun browseItem(node: BrowseNode): MediaItem = when (node) {
        is BrowseNode.Folder -> folderItem(node)
        is BrowseNode.EpisodeNode -> episodeItem(node.episode, node.progress)
        is BrowseNode.ChapterNode -> chapterItem(node)
    }

    private fun folderItem(node: BrowseNode.Folder): MediaItem {
        val title = when (node.kind) {
            BrowseNode.Folder.Kind.LATEST -> context.getString(R.string.browse_latest)
            BrowseNode.Folder.Kind.UNPLAYED -> context.getString(R.string.browse_unplayed)
            BrowseNode.Folder.Kind.ARCHIVE -> context.getString(R.string.browse_archive)
            BrowseNode.Folder.Kind.CHAPTERS -> context.getString(R.string.browse_chapters)
            BrowseNode.Folder.Kind.MONTH -> monthTitle(node.monthKey.orEmpty())
        }
        val subtitle = when (node.kind) {
            BrowseNode.Folder.Kind.CHAPTERS -> null
            else -> context.resources.getQuantityString(R.plurals.episodes_count, node.count, node.count)
        }
        return folder(node.mediaId, title, subtitle, MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS)
    }

    private fun folder(mediaId: String, title: String, subtitle: String?, type: Int): MediaItem =
        MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(type)
                    .build(),
            )
            .build()

    private fun episodeItem(episode: Episode, progress: Progress): MediaItem {
        // Android Auto zeigt damit „neu“, einen Fortschrittsbalken oder einen Haken an.
        val extras = Bundle().apply {
            putInt(
                MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                when (progress.state) {
                    PlayState.NEW -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
                    PlayState.STARTED -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                    PlayState.DONE -> MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_FULLY_PLAYED
                },
            )
            if (progress.state == PlayState.STARTED) {
                putDouble(
                    MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE,
                    PlaybackRules.fraction(progress, episode.duration).toDouble(),
                )
            }
        }
        val minutes = (episode.duration / 60).roundToInt()
        return MediaItem.Builder()
            .setMediaId(MediaIds.episode(episode.id))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(episode.displayTitle)
                    .setSubtitle(context.getString(R.string.minutes_short, minutes) + " · " + episode.topics)
                    .setArtist(podcastName)
                    .setAlbumTitle(podcastName)
                    .setDurationMs(episode.durationMs.takeIf { it > 0 })
                    .setArtworkUri(artworkUri)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }

    private fun chapterItem(node: BrowseNode.ChapterNode): MediaItem =
        MediaItem.Builder()
            .setMediaId(node.mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(node.chapter.title)
                    .setSubtitle(PlaybackRules.formatTime(node.chapter.start) + " · " + node.episode.shortTitle)
                    .setArtist(podcastName)
                    .setArtworkUri(artworkUri)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build(),
            )
            .build()

    /** `2026-12` wird „Dezember 2026“ in der Sprache des Geräts. */
    private fun monthTitle(key: String): String {
        val year = key.take(4)
        val month = key.drop(5).toIntOrNull()?.takeIf { it in 1..12 } ?: return key
        val locale = context.resources.configuration.locales[0] ?: Locale.GERMAN
        return Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + year
    }
}
