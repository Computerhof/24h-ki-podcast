package io.github.computerhof.kipodcast.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.github.computerhof.kipodcast.R
import io.github.computerhof.kipodcast.core.AppUpdate
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.ui.MainActivity

/**
 * Benachrichtigungen „Neue Folge“ und zum App-Update (bereit, Rückfrage des Systems, installiert).
 * Sie kommen vom Hintergrundlauf und vom System-Installer, nicht von einem Push-Dienst.
 */
object Notifications {
    /**
     * Leiser Kanal: Die Meldung steht in der Liste, klingelt und vibriert aber nicht – die Folge erscheint
     * früh am Morgen. Wer einen Ton möchte, stellt ihn in den Systemeinstellungen des Kanals ein.
     */
    const val CHANNEL_NEW_EPISODE = "new_episode_quiet"

    /** Kanal bis 0.2.1 (mit Ton). Die Wichtigkeit eines Kanals lässt sich nachträglich nicht senken. */
    private const val CHANNEL_NEW_EPISODE_LOUD = "new_episode"
    const val CHANNEL_UPDATE = "app_update"

    // Die Wiedergabe-Benachrichtigung von Media3 nutzt 1001; diese hier bewusst eine andere Nummer.
    private const val ID_NEW_EPISODE = 2001
    private const val ID_UPDATE = 2002

    fun ensureChannels(context: Context) {
        val episodes = NotificationChannel(
            CHANNEL_NEW_EPISODE,
            context.getString(R.string.notif_channel_new),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_new_desc)
        }
        val updates = NotificationChannel(
            CHANNEL_UPDATE,
            context.getString(R.string.notif_channel_update),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.notif_channel_update_desc)
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(listOf(episodes, updates))
        manager.deleteNotificationChannel(CHANNEL_NEW_EPISODE_LOUD)
    }

    /** Hat der Nutzer Benachrichtigungen erlaubt (Berechtigung und Systemschalter)? */
    fun canPost(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED && NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * Titel = Datum der Folge, Text = Themen. Tippen öffnet die App und spielt die Folge.
     * @param more Anzahl weiterer neuer Folgen neben [episode].
     */
    fun showNewEpisode(context: Context, episode: Episode, more: Int) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            MainActivity.openEpisodeIntent(context, episode.id, play = true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (more > 0) {
            episode.topics + "\n" + context.resources.getQuantityString(R.plurals.notif_more, more, more)
        } else {
            episode.topics
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_NEW_EPISODE)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.drawable.cover))
            .setColor(context.getColor(R.color.accent))
            .setContentTitle(episode.displayTitle)
            .setContentText(episode.topics)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ID_NEW_EPISODE, notification)
    }

    /**
     * „Update auf X.Y.Z bereit – installieren?“ mit kurzem Änderungstext. Tippen öffnet die App und
     * beginnt die Installation; ohne dieses Ja wird nichts installiert.
     */
    fun showUpdateReady(context: Context, version: String, notes: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val install = PendingIntent.getActivity(
            context,
            1,
            MainActivity.installUpdateIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val summary = AppUpdate.shortNotes(notes).ifEmpty { context.getString(R.string.update_ready_text) }
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.accent))
            .setContentTitle(context.getString(R.string.update_ready_title, version))
            .setContentText(context.getString(R.string.update_ready_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(install)
            .addAction(0, context.getString(R.string.update_action_install), install)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ID_UPDATE, notification)
    }

    /**
     * Das System hat das Update installiert und die App dabei beendet. Tippen öffnet sie wieder –
     * von selbst darf sie das nicht.
     */
    fun showUpdateInstalled(context: Context, version: String) = showUpdateStatus(
        context,
        title = context.getString(R.string.update_installed_title, version),
        text = context.getString(R.string.update_installed_notification),
    )

    /** Das System wartet auf die Bestätigung des Nutzers, die App ist aber nicht zu sehen. Tippen öffnet sie. */
    fun showUpdateNeedsConfirmation(context: Context, version: String) = showUpdateStatus(
        context,
        title = context.getString(R.string.update_confirm_title, version),
        text = context.getString(R.string.update_confirm_notification),
    )

    private fun showUpdateStatus(context: Context, title: String, text: String) {
        // Die Prüfung steht hier ausgeschrieben, weil Lint sie nur so als Prüfung der Berechtigung erkennt.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = PendingIntent.getActivity(
            context,
            2,
            MainActivity.openIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.accent))
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ID_UPDATE, notification)
    }

    fun cancelUpdate(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_UPDATE)
    }

    fun cancelNewEpisode(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_NEW_EPISODE)
    }

    /** Öffnet die Benachrichtigungs-Einstellungen der App im System. */
    fun settingsIntent(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
