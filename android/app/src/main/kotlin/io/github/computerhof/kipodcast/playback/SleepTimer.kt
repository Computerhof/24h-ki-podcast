package io.github.computerhof.kipodcast.playback

import android.os.SystemClock
import io.github.computerhof.kipodcast.core.PlaybackRules

/** Schlaf-Timer: aus, nach einer Zahl von Minuten oder am Ende des laufenden Kapitels. */
sealed interface SleepTimer {
    data object Off : SleepTimer

    /** [endsAtElapsedMs] bezieht sich auf [SystemClock.elapsedRealtime]. */
    data class Minutes(val minutes: Int, val endsAtElapsedMs: Long) : SleepTimer

    data object ChapterEnd : SleepTimer

    companion object {
        fun minutes(minutes: Int): SleepTimer =
            Minutes(minutes, SystemClock.elapsedRealtime() + minutes * 60_000L)

        /** Reihenfolge beim Durchschalten, wie im Web-Player: aus, 10, 20, 30 Minuten, Kapitelende. */
        fun next(current: SleepTimer): SleepTimer = when (current) {
            Off -> minutes(PlaybackRules.SLEEP_MINUTES.first())
            is Minutes -> {
                val following = PlaybackRules.SLEEP_MINUTES.firstOrNull { it > current.minutes }
                if (following != null) minutes(following) else ChapterEnd
            }
            ChapterEnd -> Off
        }
    }
}
