package io.github.computerhof.kipodcast.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import io.github.computerhof.kipodcast.appContainer
import io.github.computerhof.kipodcast.notify.Notifications

/**
 * Nimmt die Rückmeldungen des Systems zu einer Installationssitzung entgegen: seine Rückfrage an den
 * Nutzer und das Ergebnis. Der Empfänger ist nicht exportiert; nur das System erreicht ihn über den
 * beim Abschicken der Sitzung übergebenen Auftrag. Er steht im Manifest und wird deshalb auch
 * gerufen, wenn die App gerade nicht läuft – nach einem gelungenen Update schon in der neuen Version.
 *
 * Name und Aktion dürfen sich nicht ändern: Die Erfolgsmeldung zu einer Sitzung der alten Version
 * kommt bei der neuen an.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_STATUS) return
        val updater = context.appContainer.updater
        val session = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Das System möchte selbst noch einmal fragen. Seinen Dialog öffnet die Oberfläche der App
            // (siehe UpdateUi): Von hier aus, einem Empfänger, darf eine App nicht in jedem Fall ein
            // Fenster öffnen – und das System sagt es nicht, wenn es den Versuch verwirft.
            val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            val version = updater.onUserActionRequired(session, confirm) ?: return
            if (!updater.uiVisible) Notifications.showUpdateNeedsConfirmation(context, version.toString())
            return
        }
        updater.onInstallResult(session, status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        if (status == PackageInstaller.STATUS_SUCCESS) {
            // Das System hat die App zum Ersetzen beendet; von selbst öffnet sie sich nicht wieder.
            val report = updater.report.value
            if (report != null && report.success && !updater.uiVisible) {
                Notifications.showUpdateInstalled(context, report.version.toString())
            }
        }
    }

    companion object {
        const val ACTION_STATUS = "io.github.computerhof.kipodcast.UPDATE_INSTALL_STATUS"
    }
}
