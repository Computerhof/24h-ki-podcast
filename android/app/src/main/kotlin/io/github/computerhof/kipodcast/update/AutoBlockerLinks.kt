package io.github.computerhof.kipodcast.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import io.github.computerhof.kipodcast.core.AutoBlocker
import io.github.computerhof.kipodcast.core.AutoBlockerTarget

/**
 * Der Weg zu Samsungs Auto Blocker auf diesem Gerät.
 *
 * @param intent öffnet das Ziel; `null` bei [AutoBlockerTarget.NONE]
 * @param directName Klassenname der Auto-Blocker-Seite, falls das Gerät eine anbietet (für den Support)
 */
data class AutoBlockerLink(val target: AutoBlockerTarget, val intent: Intent?, val directName: String?)

/**
 * Findet auf Samsung-Geräten den Weg zum Auto Blocker. Die App öffnet damit nur eine Seite der Einstellungen;
 * ein- und ausschalten tut der Nutzer selbst.
 *
 * Samsung dokumentiert keine Absicht (Intent), die direkt zum Auto Blocker führt. Einen direkten Sprung gibt es
 * deshalb nur, wenn die Einstellungen des Geräts selbst eine für fremde Apps freigegebene Seite anbieten, in
 * deren Namen „AutoBlock“ steht, die keine Berechtigung verlangt und die sich auflösen lässt. Sonst geht es zu
 * „Sicherheit und Datenschutz“ (`Settings.ACTION_SECURITY_SETTINGS`, Android-Standard), sonst zu den
 * Einstellungen (`Settings.ACTION_SETTINGS`). Welcher Weg gewählt wurde, steht im Protokoll und in den
 * Einstellungen der App unter „App-Update“.
 */
class AutoBlockerLinks(private val context: Context) {
    /** Kann es hier einen Auto Blocker geben (Samsung)? Auf anderen Geräten bleibt der Updater wie bisher. */
    val applies: Boolean = AutoBlocker.applies(Build.MANUFACTURER)

    @Volatile
    private var cached: AutoBlockerLink? = null

    /** Der Weg zum Auto Blocker; beim ersten Aufruf gesucht (Paketabfrage – nicht auf dem Hauptthread aufrufen). */
    fun link(): AutoBlockerLink = cached ?: resolve().also { cached = it }

    private fun resolve(): AutoBlockerLink {
        val direct = directIntent()
        val security = Intent(Settings.ACTION_SECURITY_SETTINGS)
        val settings = Intent(Settings.ACTION_SETTINGS)
        val target = AutoBlocker.target(
            directResolvable = direct != null,
            securityResolvable = resolvable(security),
            settingsResolvable = resolvable(settings),
        )
        val intent = when (target) {
            AutoBlockerTarget.DIRECT -> direct
            AutoBlockerTarget.SECURITY -> security
            AutoBlockerTarget.SETTINGS -> settings
            AutoBlockerTarget.NONE -> null
        }
        val name = direct?.component?.className
        Log.i(TAG, "Auto Blocker: Weg $target${name?.let { " ($it)" }.orEmpty()}")
        return AutoBlockerLink(target, intent, name)
    }

    private fun resolvable(intent: Intent): Boolean = runCatching {
        context.packageManager.resolveActivity(
            intent,
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
        ) != null
    }.getOrDefault(false)

    /**
     * Eine Seite der Einstellungen, die nach dem Auto Blocker benannt, für fremde Apps freigegeben und ohne
     * Berechtigung zu öffnen ist – oder `null`. Gibt es mehrere, gewinnt der kürzeste Name (die Hauptseite).
     */
    private fun directIntent(): Intent? = runCatching {
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
        val activities = context.packageManager.getPackageInfo(SETTINGS_PACKAGE, flags).activities.orEmpty()
        activities
            .filter { it.exported && it.enabled && it.permission == null && it.name.contains(NAME_HINT, ignoreCase = true) }
            .minByOrNull { it.name.length }
            ?.let { Intent().setClassName(it.packageName, it.name) }
            ?.takeIf { explicit ->
                context.packageManager.resolveActivity(explicit, PackageManager.ResolveInfoFlags.of(0L)) != null
            }
    }.getOrNull()

    private companion object {
        const val TAG = "KiPodcastUpdate"
        const val SETTINGS_PACKAGE = "com.android.settings"
        const val NAME_HINT = "autoblock"
    }
}
