package io.github.computerhof.kipodcast.playback

import android.content.Context
import android.util.Log
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.Observer

/**
 * Ist das Telefon gerade mit Android Auto verbunden? Die Auskunft gibt Android Auto selbst über
 * [CarConnection]: einmal beim [start] und danach bei jedem Verbinden und Trennen.
 *
 * Ob ein Controller von Android Auto an der Mediensitzung hängt, taugt dafür nicht: Das sagt nur, dass
 * dessen App verbunden ist, nicht ein Auto, und klassische Controller führt Media3 nach dem letzten Befehl
 * nur über eine Zeitspanne weiter – vom Trennen erfährt die Sitzung nichts.
 *
 * Solange keine Antwort da ist – oder wenn Android Auto fehlt –, gilt „nicht verbunden“.
 */
class AndroidAutoConnection(context: Context) {
    private val type = CarConnection(context.applicationContext).type
    private val observer = Observer<Int> { value ->
        connected = value == CarConnection.CONNECTION_TYPE_PROJECTION
        Log.i(TAG, "Android Auto verbunden: $connected (Typ $value)")
    }

    var connected = false
        private set

    /** Beginnt zu beobachten (Haupt-Thread). */
    fun start() = type.observeForever(observer)

    fun stop() {
        type.removeObserver(observer)
        connected = false
    }

    private companion object {
        const val TAG = "KiPodcastAuto"
    }
}
