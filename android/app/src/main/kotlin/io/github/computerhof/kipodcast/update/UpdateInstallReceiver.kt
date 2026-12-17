package io.github.computerhof.kipodcast.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import io.github.computerhof.kipodcast.appContainer

/**
 * Nimmt die Rückmeldung des Systems zu einer Installationssitzung entgegen. Der Empfänger ist nicht
 * exportiert; nur das System erreicht ihn über den beim Abschicken der Sitzung übergebenen Auftrag.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_STATUS) return
        val updater = context.appContainer.updater
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Das System möchte selbst noch einmal fragen: seinen Bestätigungsdialog zeigen.
            val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            val shown = confirm != null && runCatching {
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (!shown) updater.onInstallResult(PackageInstaller.STATUS_FAILURE_ABORTED, null)
            return
        }
        updater.onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }

    companion object {
        const val ACTION_STATUS = "io.github.computerhof.kipodcast.UPDATE_INSTALL_STATUS"
    }
}
