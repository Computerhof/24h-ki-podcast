package io.github.computerhof.kipodcast.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.computerhof.kipodcast.core.AutoUpdate
import io.github.computerhof.kipodcast.core.UpdateNetwork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Sagt dem Updater, ob die App gerade über ein WLAN ins Internet geht, und bricht ab, wenn es wegfällt. */
class UpdateNetworks(context: Context) {
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    fun current(): UpdateNetwork = classify(manager.activeNetwork?.let(manager::getNetworkCapabilities))

    /** Das jetzige Netz und jeder Wechsel. */
    val changes: Flow<UpdateNetwork> = callbackFlow {
        trySend(current())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(classify(capabilities))
            }

            override fun onLost(network: Network) {
                trySend(UpdateNetwork.OFFLINE)
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged()

    /**
     * Führt [block] aus, solange [allowed] gilt, und bricht ihn sonst ab. So läuft ein im WLAN begonnener
     * Download nicht über Mobilfunk weiter. Ergebnis `null`, wenn abgebrochen wurde.
     */
    suspend fun <T : Any> whileAllowed(allowed: Flow<Boolean>, block: suspend () -> T): T? = coroutineScope {
        val work = async { block() }
        val watch = launch {
            allowed.first { !it }
            work.cancel()
        }
        try {
            work.await()
        } catch (e: CancellationException) {
            // Wurde der Auftrag selbst abgebrochen (nicht nur der Download), gilt das weiter.
            ensureActive()
            null
        } finally {
            watch.cancel()
        }
    }

    // Ob das System das Netz als „funktionierend“ geprüft hat, zählt hier nicht: Manche Firmen-Firewall sperrt
    // nur diese Prüfung. Die geplanten Aufträge des Systems laufen dort nicht, das Laden beim Öffnen schon.
    private fun classify(capabilities: NetworkCapabilities?): UpdateNetwork = AutoUpdate.network(
        online = capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
        cellular = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true,
        wifiOrCable = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true,
        metered = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) != true,
    )
}
