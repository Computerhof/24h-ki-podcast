package io.github.computerhof.kipodcast.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Fernbedienung für alles, was die Wiedergabe von außerhalb der Oberfläche steuert (Kachel in den
 * Schnelleinstellungen). Sie verbindet sich kurz mit dem Wiedergabedienst, schickt einen seiner
 * Befehle und wartet dessen Antwort ab. Was der Befehl bedeutet, entscheidet allein der Dienst.
 */
object PlaybackRemote {
    private const val TAG = "KiPodcastRemote"
    private const val TIMEOUT_MS = 15_000L

    /**
     * So lange bleibt die Verbindung nach einem Befehl bestehen. Der Dienst lebt, solange jemand mit
     * ihm verbunden ist oder er im Vordergrund spielt; die Frist überbrückt die Zeit, bis er nach
     * „Abspielen“ in den Vordergrund gegangen ist.
     */
    private const val HOLD_MS = 3_000L

    /** Schickt [command] (eine der Konstanten `COMMAND_…` des Dienstes). Gibt zurück, ob er ausgeführt wurde. */
    suspend fun send(context: Context, command: String): Boolean = withContext(Dispatchers.Main.immediate) {
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val controller = withTimeoutOrNull(TIMEOUT_MS) {
            runCatching { MediaController.Builder(app, token).buildAsync().await() }.getOrNull()
        }
        if (controller == null) {
            Log.w(TAG, "Keine Verbindung zum Wiedergabedienst ($command)")
            return@withContext false
        }
        try {
            val result = withTimeoutOrNull(TIMEOUT_MS) {
                runCatching { controller.sendCustomCommand(SessionCommand(command, Bundle.EMPTY), Bundle.EMPTY).await() }
                    .getOrNull()
            }
            val done = result?.resultCode == SessionResult.RESULT_SUCCESS
            Log.i(TAG, "$command -> ${result?.resultCode}")
            if (done) delay(HOLD_MS)
            done
        } finally {
            controller.release()
        }
    }
}
