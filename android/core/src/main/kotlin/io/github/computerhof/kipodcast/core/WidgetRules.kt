package io.github.computerhof.kipodcast.core

/**
 * Was das Widget auf dem Startbildschirm zeigt: die Folge, ihr laufendes Kapitel und wie weit sie
 * gehört ist ([fraction] von 0 bis 1). Ohne Folgenliste ist [episode] `null`.
 */
data class WidgetState(
    val episode: Episode?,
    val chapterIndex: Int,
    val fraction: Float,
)

object WidgetRules {
    /**
     * Die Folge für das Widget – dieselbe, die ein Tipper auf „Abspielen“ starten würde: die Folge im
     * Player ([loadedId]); sonst die zuletzt gehörte ([lastPlayedId]), wenn sie nicht zu Ende ist;
     * sonst die nächste ungehörte; sonst die neueste. [episodes] ist nach Datum sortiert, neueste zuerst.
     */
    fun episode(
        episodes: List<Episode>,
        loadedId: String?,
        lastPlayedId: String?,
        progress: (String) -> Progress,
    ): Episode? {
        episodes.firstOrNull { it.id == loadedId }?.let { return it }
        val last = episodes.firstOrNull { it.id == lastPlayedId }
        if (last != null && !progress(last.id).done) return last
        return PlaybackRules.nextUnplayed(episodes, null, progress) ?: episodes.firstOrNull()
    }

    /**
     * Stand des Widgets. Für die Folge im Player gilt deren laufendes Kapitel ([loadedChapter], sofern
     * bekannt); sonst ergibt es sich aus der gemerkten Stelle.
     */
    fun state(
        episodes: List<Episode>,
        loadedId: String?,
        loadedChapter: Int,
        lastPlayedId: String?,
        progress: (String) -> Progress,
    ): WidgetState {
        val episode = episode(episodes, loadedId, lastPlayedId, progress) ?: return WidgetState(null, -1, 0f)
        val heard = progress(episode.id)
        val chapter = when {
            episode.chapters.isEmpty() -> -1
            episode.id == loadedId && loadedChapter in episode.chapters.indices -> loadedChapter
            else -> PlaybackRules.chapterIndex(episode.chapters, heard.position)
        }
        val fraction = when {
            heard.done -> 1f
            episode.duration <= 0 -> 0f
            else -> (heard.position / episode.duration).toFloat().coerceIn(0f, 1f)
        }
        return WidgetState(episode, chapter, fraction)
    }
}
