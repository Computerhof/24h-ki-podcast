package io.github.computerhof.kipodcast.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import io.github.computerhof.kipodcast.core.PlaybackRules
import io.github.computerhof.kipodcast.core.Progress
import io.github.computerhof.kipodcast.core.SyncRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** Hörstand je Folge. Liegt nur auf dem Gerät und wird nie übertragen. */
interface ProgressStore {
    val all: StateFlow<Map<String, Progress>>
    fun get(id: String): Progress = all.value[id] ?: Progress.NONE
    fun setPosition(id: String, seconds: Double)

    /** Als gehört markieren setzt die Position zurück; als ungehört ebenso (wie im Web-Player). */
    fun setDone(id: String, done: Boolean)
}

class PrefsProgressStore(context: Context) : ProgressStore {
    private val prefs: SharedPreferences = context.getSharedPreferences("progress", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    override val all: StateFlow<Map<String, Progress>> = state.asStateFlow()

    private fun load(): Map<String, Progress> {
        val result = HashMap<String, Progress>()
        for ((key, value) in prefs.all) {
            when {
                key.startsWith(POSITION) && value is Float -> {
                    val id = key.removePrefix(POSITION)
                    result[id] = (result[id] ?: Progress.NONE).copy(position = value.toDouble())
                }
                key.startsWith(DONE) && value == true -> {
                    val id = key.removePrefix(DONE)
                    result[id] = (result[id] ?: Progress.NONE).copy(done = true)
                }
            }
        }
        return result
    }

    override fun setPosition(id: String, seconds: Double) {
        val position = seconds.coerceAtLeast(0.0)
        state.update { it + (id to (it[id] ?: Progress.NONE).copy(position = position)) }
        prefs.edit { putFloat(POSITION + id, position.toFloat()) }
    }

    override fun setDone(id: String, done: Boolean) {
        state.update { it + (id to Progress(position = 0.0, done = done)) }
        prefs.edit {
            remove(POSITION + id)
            if (done) putBoolean(DONE + id, true) else remove(DONE + id)
        }
    }

    private companion object {
        const val POSITION = "pos."
        const val DONE = "done."
    }
}

/** Einstellungen, die der Nutzer ändern kann. */
data class Settings(
    val speed: Float = 1f,
    /** „Danach: nächste ungehörte“ */
    val autoNext: Boolean = false,
    val autoDownload: Boolean = true,
    val wifiOnly: Boolean = true,
    /** So viele Downloads bleiben; 0 = nie automatisch löschen. */
    val keepCount: Int = SyncRules.DEFAULT_KEEP,
    val notifyNewEpisodes: Boolean = true,
    /** Neue App-Versionen automatisch im WLAN laden (gefragt wird vor dem Installieren trotzdem). */
    val autoUpdate: Boolean = true,
    /** Farben des Geräts (Material You) statt der Farben der Website. */
    val dynamicColors: Boolean = true,
)

interface SettingsStore {
    val settings: StateFlow<Settings>
    fun update(transform: (Settings) -> Settings)

    /** Neueste Folge, die die App schon kennt; Grundlage für „neue Folge“. */
    var lastSeenEpisodeId: String?

    /** Zeitpunkt der letzten erfolgreichen Abfrage des Index. */
    var lastCheckMs: Long

    /** Zuletzt geladene Folge, für das Fortsetzen per Kopfhörertaste oder im Auto. */
    var lastPlayedEpisodeId: String?

    /** Wurde die Frage nach der Benachrichtigungs-Berechtigung schon beantwortet oder weggeklickt? */
    var notificationPromptHandled: Boolean

    /** Wurde die Sprache der Oberfläche schon einmal auf den Standard (Deutsch) gestellt? */
    var languageDefaultApplied: Boolean

    fun etag(name: String): String?
    fun setEtag(name: String, value: String?)
}

class PrefsSettingsStore(context: Context) : SettingsStore {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    override val settings: StateFlow<Settings> = state.asStateFlow()

    private fun load(): Settings {
        val defaults = Settings()
        return Settings(
            speed = PlaybackRules.nearestSpeed(prefs.getFloat("speed", defaults.speed)),
            autoNext = prefs.getBoolean("autoNext", defaults.autoNext),
            autoDownload = prefs.getBoolean("autoDownload", defaults.autoDownload),
            wifiOnly = prefs.getBoolean("wifiOnly", defaults.wifiOnly),
            keepCount = prefs.getInt("keepCount", defaults.keepCount).takeIf { it in SyncRules.KEEP_CHOICES }
                ?: defaults.keepCount,
            notifyNewEpisodes = prefs.getBoolean("notifyNewEpisodes", defaults.notifyNewEpisodes),
            autoUpdate = prefs.getBoolean("autoUpdate", defaults.autoUpdate),
            dynamicColors = prefs.getBoolean("dynamicColors", defaults.dynamicColors),
        )
    }

    override fun update(transform: (Settings) -> Settings) {
        val next = state.updateAndGet(transform)
        prefs.edit {
            putFloat("speed", next.speed)
            putBoolean("autoNext", next.autoNext)
            putBoolean("autoDownload", next.autoDownload)
            putBoolean("wifiOnly", next.wifiOnly)
            putInt("keepCount", next.keepCount)
            putBoolean("notifyNewEpisodes", next.notifyNewEpisodes)
            putBoolean("autoUpdate", next.autoUpdate)
            putBoolean("dynamicColors", next.dynamicColors)
        }
    }

    override var lastSeenEpisodeId: String?
        get() = prefs.getString("lastSeenEpisodeId", null)
        set(value) = prefs.edit { putString("lastSeenEpisodeId", value) }

    override var lastCheckMs: Long
        get() = prefs.getLong("lastCheckMs", 0L)
        set(value) = prefs.edit { putLong("lastCheckMs", value) }

    override var lastPlayedEpisodeId: String?
        get() = prefs.getString("lastPlayedEpisodeId", null)
        set(value) = prefs.edit { putString("lastPlayedEpisodeId", value) }

    override var notificationPromptHandled: Boolean
        get() = prefs.getBoolean("notificationPromptHandled", false)
        set(value) = prefs.edit { putBoolean("notificationPromptHandled", value) }

    override var languageDefaultApplied: Boolean
        get() = prefs.getBoolean("languageDefaultApplied", false)
        set(value) = prefs.edit { putBoolean("languageDefaultApplied", value) }

    override fun etag(name: String): String? = prefs.getString("etag.$name", null)

    override fun setEtag(name: String, value: String?) = prefs.edit {
        if (value == null) remove("etag.$name") else putString("etag.$name", value)
    }
}
