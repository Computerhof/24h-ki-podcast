package io.github.computerhof.kipodcast.ui

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import io.github.computerhof.kipodcast.R

/**
 * Kurzbefehle am App-Symbol (lange drücken): „Weiterhören“ und „Neueste Folge“. Sie werden beim Start
 * angemeldet und nicht im Manifest, weil ihr Ziel den Paketnamen der jeweiligen Bauart braucht.
 */
object AppShortcuts {
    fun publish(context: Context) {
        val manager = context.getSystemService(ShortcutManager::class.java) ?: return
        val resume = ShortcutInfo.Builder(context, "continue")
            .setShortLabel(context.getString(R.string.shortcut_continue))
            .setLongLabel(context.getString(R.string.shortcut_continue_long))
            .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_continue))
            .setIntent(MainActivity.continueIntent(context))
            .setRank(0)
            .build()
        val latest = ShortcutInfo.Builder(context, "latest")
            .setShortLabel(context.getString(R.string.shortcut_latest))
            .setLongLabel(context.getString(R.string.shortcut_latest_long))
            .setIcon(Icon.createWithResource(context, R.drawable.ic_shortcut_latest))
            .setIntent(MainActivity.playLatestIntent(context))
            .setRank(1)
            .build()
        // Manche Launcher lehnen Kurzbefehle ab oder drosseln das Anmelden; die App läuft auch ohne.
        runCatching { manager.setDynamicShortcuts(listOf(resume, latest)) }
    }
}
