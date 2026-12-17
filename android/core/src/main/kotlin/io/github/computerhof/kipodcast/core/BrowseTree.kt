package io.github.computerhof.kipodcast.core

/** Kennungen der Einträge im Browse-Baum (Android Auto, Assistent, Bluetooth-Browser). */
object MediaIds {
    const val ROOT = "root"
    const val LATEST = "latest"
    const val UNPLAYED = "unplayed"
    const val ARCHIVE = "archive"
    const val CHAPTERS = "chapters"

    private const val MONTH = "month:"
    private const val EPISODE = "ep:"
    private const val CHAPTER = "ch:"

    fun month(key: String): String = MONTH + key
    fun episode(id: String): String = EPISODE + id
    fun chapter(episodeId: String, index: Int): String = "$CHAPTER$episodeId:$index"

    sealed interface Ref {
        data object Root : Ref
        data object Latest : Ref
        data object Unplayed : Ref
        data object Archive : Ref
        data object Chapters : Ref
        data class Month(val key: String) : Ref
        data class EpisodeRef(val id: String) : Ref
        data class ChapterRef(val episodeId: String, val index: Int) : Ref
    }

    fun parse(mediaId: String): Ref? = when {
        mediaId == ROOT -> Ref.Root
        mediaId == LATEST -> Ref.Latest
        mediaId == UNPLAYED -> Ref.Unplayed
        mediaId == ARCHIVE -> Ref.Archive
        mediaId == CHAPTERS -> Ref.Chapters
        mediaId.startsWith(MONTH) -> Ref.Month(mediaId.removePrefix(MONTH))
        mediaId.startsWith(EPISODE) -> mediaId.removePrefix(EPISODE).takeIf { it.isNotEmpty() }?.let { Ref.EpisodeRef(it) }
        mediaId.startsWith(CHAPTER) -> {
            val rest = mediaId.removePrefix(CHAPTER)
            val cut = rest.lastIndexOf(':')
            val index = if (cut > 0) rest.substring(cut + 1).toIntOrNull() else null
            if (index != null && index >= 0) Ref.ChapterRef(rest.substring(0, cut), index) else null
        }
        else -> null
    }

    /** Folge, zu der eine abspielbare Kennung gehört (Folge oder Kapitel). */
    fun episodeIdOf(mediaId: String): String? = when (val ref = parse(mediaId)) {
        is Ref.EpisodeRef -> ref.id
        is Ref.ChapterRef -> ref.episodeId
        else -> null
    }
}

/** Ein Eintrag im Browse-Baum. Titel der Ordner vergibt die App (übersetzbar). */
sealed interface BrowseNode {
    val mediaId: String

    data class Folder(
        override val mediaId: String,
        val kind: Kind,
        /** Nur bei [Kind.MONTH]: `JJJJ-MM`. */
        val monthKey: String? = null,
        val count: Int = 0,
        val unplayed: Int = 0,
    ) : BrowseNode {
        enum class Kind { LATEST, UNPLAYED, ARCHIVE, CHAPTERS, MONTH }
    }

    data class EpisodeNode(val episode: Episode, val progress: Progress) : BrowseNode {
        override val mediaId: String get() = MediaIds.episode(episode.id)
    }

    data class ChapterNode(val episode: Episode, val index: Int) : BrowseNode {
        override val mediaId: String get() = MediaIds.chapter(episode.id, index)
        val chapter: Chapter get() = episode.chapters[index]
    }
}

/**
 * Browse-Baum: Neueste, Ungehört, Archiv nach Monat, Kapitel der laufenden Folge.
 * „Ungehört“ enthält hier alle nicht fertig gehörten Folgen, damit man im Auto auch
 * angefangene Folgen schnell wiederfindet.
 */
class BrowseTree(
    private val episodes: List<Episode>,
    private val progress: (String) -> Progress,
    /** Folge, deren Kapitel angeboten werden (die geladene; sonst die neueste). */
    private val currentEpisodeId: String? = null,
) {
    private val chapterEpisode: Episode?
        get() = episodes.firstOrNull { it.id == currentEpisodeId } ?: episodes.firstOrNull()

    fun episode(id: String): Episode? = episodes.firstOrNull { it.id == id }

    /** Kinder eines Ordners, oder `null` wenn es den Ordner nicht gibt. */
    fun children(parentId: String): List<BrowseNode>? = when (val ref = MediaIds.parse(parentId)) {
        MediaIds.Ref.Root -> rootFolders()
        MediaIds.Ref.Latest -> episodes.take(LATEST_LIMIT).map(::node)
        MediaIds.Ref.Unplayed -> notDone().take(LIST_LIMIT).map(::node)
        MediaIds.Ref.Archive -> Archive.groupByMonth(episodes, progress).map {
            BrowseNode.Folder(MediaIds.month(it.key), BrowseNode.Folder.Kind.MONTH, it.key, it.episodes.size, it.unplayed)
        }
        is MediaIds.Ref.Month -> episodes.filter { it.monthKey == ref.key }.takeIf { it.isNotEmpty() }?.map(::node)
        MediaIds.Ref.Chapters -> chapterEpisode?.let { e -> e.chapters.indices.map { BrowseNode.ChapterNode(e, it) } }.orEmpty()
        else -> null
    }

    /** Einzelner Eintrag zu einer Kennung. */
    fun item(mediaId: String): BrowseNode? = when (val ref = MediaIds.parse(mediaId)) {
        is MediaIds.Ref.EpisodeRef -> episode(ref.id)?.let(::node)
        is MediaIds.Ref.ChapterRef -> episode(ref.episodeId)?.takeIf { ref.index in it.chapters.indices }
            ?.let { BrowseNode.ChapterNode(it, ref.index) }
        is MediaIds.Ref.Month -> children(mediaId)?.let { list ->
            BrowseNode.Folder(mediaId, BrowseNode.Folder.Kind.MONTH, ref.key, list.size)
        }
        MediaIds.Ref.Latest, MediaIds.Ref.Unplayed, MediaIds.Ref.Archive, MediaIds.Ref.Chapters ->
            rootFolders().firstOrNull { it.mediaId == mediaId }
        else -> null
    }

    /** Suche für Sprachbefehle: gleiche Regeln wie im Archiv, ohne `suche.json`. */
    fun search(query: String, searchIndex: Map<String, List<String>>? = null): List<BrowseNode.EpisodeNode> {
        if (TextSearch.tokens(query).isEmpty()) return emptyList()
        return Archive(episodes, searchIndex).filter(ArchiveFilter.ALL, query, progress).take(LIST_LIMIT).map(::node)
    }

    private fun rootFolders(): List<BrowseNode.Folder> = listOf(
        BrowseNode.Folder(MediaIds.LATEST, BrowseNode.Folder.Kind.LATEST, count = minOf(episodes.size, LATEST_LIMIT)),
        BrowseNode.Folder(MediaIds.UNPLAYED, BrowseNode.Folder.Kind.UNPLAYED, count = notDone().size),
        BrowseNode.Folder(MediaIds.ARCHIVE, BrowseNode.Folder.Kind.ARCHIVE, count = episodes.size),
        BrowseNode.Folder(MediaIds.CHAPTERS, BrowseNode.Folder.Kind.CHAPTERS, count = chapterEpisode?.chapters?.size ?: 0),
    )

    private fun notDone(): List<Episode> = episodes.filter { !progress(it.id).done }

    private fun node(e: Episode) = BrowseNode.EpisodeNode(e, progress(e.id))

    companion object {
        const val LATEST_LIMIT = 15
        const val LIST_LIMIT = 100
    }
}
