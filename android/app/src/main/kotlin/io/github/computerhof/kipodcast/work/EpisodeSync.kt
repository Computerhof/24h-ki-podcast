package io.github.computerhof.kipodcast.work

import android.content.Context
import io.github.computerhof.kipodcast.AppContainer
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.core.SyncRules
import io.github.computerhof.kipodcast.notify.Notifications
import io.github.computerhof.kipodcast.playback.ExternalControls
import java.io.IOException

/**
 * Ein Abgleich mit der Podcast-Seite: Folgenliste holen, neue Folgen erkennen, melden und das
 * Vorladen anstoßen. Wird vom Hintergrundlauf und beim Öffnen der App benutzt.
 */
class EpisodeSync(private val context: Context, private val container: AppContainer) {

    /**
     * @param notify Benachrichtigung zeigen, wenn eine neue Folge da ist (nur im Hintergrund sinnvoll).
     * @return die neu erschienenen Folgen, neueste zuerst.
     */
    @Throws(IOException::class)
    suspend fun run(notify: Boolean): List<Episode> {
        val repository = container.repository
        val store = container.settings
        val changed = repository.refresh()
        val episodes = repository.episodes.value

        val lastSeen = store.lastSeenEpisodeId
        val fresh = SyncRules.newEpisodes(episodes, lastSeen)
        val newest = episodes.firstOrNull()?.id
        if (newest != null && (lastSeen == null || newest > lastSeen)) store.lastSeenEpisodeId = newest
        store.lastCheckMs = System.currentTimeMillis()

        if (changed || repository.searchIndex.value == null) repository.refreshSearchIndex()

        val settings = store.settings.value
        if (notify && fresh.isNotEmpty() && settings.notifyNewEpisodes) {
            Notifications.showNewEpisode(context, fresh.first(), fresh.size - 1)
        }
        if (settings.autoDownload) DownloadWorker.enqueueAuto(context, settings.wifiOnly)
        // Das Widget zeigt die neue Folge, sobald sie bekannt ist.
        if (changed) ExternalControls.refresh(context)
        return fresh
    }
}
