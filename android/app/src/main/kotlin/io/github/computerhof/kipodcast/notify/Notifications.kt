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
import io.github.computerhof.kipodcast.core.Episode
import io.github.computerhof.kipodcast.ui.MainActivity

/** Benachrichtigung „Neue Folge“. Kommt vom stündlichen Hintergrundlauf, nicht von einem Push-Dienst. */
object Notifications {
    const val CHANNEL_NEW_EPISODE = "new_episode"

    // Die Wiedergabe-Benachrichtigung von Media3 nutzt 1001; diese hier bewusst eine andere Nummer.
    private const val ID_NEW_EPISODE = 2001

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_NEW_EPISODE,
            context.getString(R.string.notif_channel_new),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notif_channel_new_desc)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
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

    fun cancelNewEpisode(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID_NEW_EPISODE)
    }

    /** Öffnet die Benachrichtigungs-Einstellungen der App im System. */
    fun settingsIntent(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
