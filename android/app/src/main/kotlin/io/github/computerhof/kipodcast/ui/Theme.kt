package io.github.computerhof.kipodcast.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** Farben der Website (dunkles Design, Akzent Orange); sie gelten, solange die Farben des Geräts aus sind. */
private object Website {
    val Background = Color(0xFF0F1115)
    val Card = Color(0xFF181B22)
    val Line = Color(0xFF262A33)
    val Foreground = Color(0xFFECEEF2)
    val Muted = Color(0xFF9097A3)
    val Accent = Color(0xFFF5A524)
    val AccentLight = Color(0xFFFFCF73)
    val Button = Color(0xFF20242D)
    val Pill = Color(0xFF14171D)
    val OnAccent = Color(0xFF111111)
}

/**
 * Farben der Oberfläche. Ausgangswerte sind die der Website. Mit „Farben des Geräts“ (Material You)
 * stellt [KiPodcastTheme] sie auf die dunkle Palette um, die Android aus dem Hintergrundbild ableitet;
 * die Rollen bleiben dieselben (Hintergrund, Karte, Linie, Akzent …). Die Werte sind beobachtbar:
 * Wer sie liest, zeichnet sich bei einem Wechsel neu.
 */
object Brand {
    var Background by mutableStateOf(Website.Background)
        private set
    var Card by mutableStateOf(Website.Card)
        private set
    var Line by mutableStateOf(Website.Line)
        private set
    var Foreground by mutableStateOf(Website.Foreground)
        private set
    var Muted by mutableStateOf(Website.Muted)
        private set
    var Accent by mutableStateOf(Website.Accent)
        private set
    var AccentLight by mutableStateOf(Website.AccentLight)
        private set
    var Button by mutableStateOf(Website.Button)
        private set
    var Pill by mutableStateOf(Website.Pill)
        private set
    var OnAccent by mutableStateOf(Website.OnAccent)
        private set

    /** „Gehört“ bleibt grün, unabhängig von der Palette. */
    val Done = Color(0xFF6FCF97)

    /** Übernimmt die Palette des Geräts ([scheme]) oder – mit `null` – wieder die Farben der Website. */
    internal fun adopt(scheme: ColorScheme?) {
        Background = scheme?.surface ?: Website.Background
        Card = scheme?.surfaceContainer ?: Website.Card
        Line = scheme?.outlineVariant ?: Website.Line
        Foreground = scheme?.onSurface ?: Website.Foreground
        Muted = scheme?.onSurfaceVariant ?: Website.Muted
        Accent = scheme?.primary ?: Website.Accent
        AccentLight = scheme?.primary ?: Website.AccentLight
        Button = scheme?.surfaceContainerHigh ?: Website.Button
        Pill = scheme?.surfaceContainerLow ?: Website.Pill
        OnAccent = scheme?.onPrimary ?: Website.OnAccent
    }
}

private val WebsiteColors = darkColorScheme(
    primary = Website.Accent,
    onPrimary = Website.OnAccent,
    primaryContainer = Color(0xFF3B2A0A),
    onPrimaryContainer = Website.AccentLight,
    secondary = Website.AccentLight,
    onSecondary = Website.OnAccent,
    secondaryContainer = Color(0xFF3B2A0A),
    onSecondaryContainer = Website.AccentLight,
    tertiary = Website.AccentLight,
    onTertiary = Website.OnAccent,
    background = Website.Background,
    onBackground = Website.Foreground,
    surface = Website.Background,
    onSurface = Website.Foreground,
    surfaceVariant = Website.Card,
    onSurfaceVariant = Website.Muted,
    surfaceContainerLowest = Website.Background,
    surfaceContainerLow = Website.Card,
    surfaceContainer = Website.Card,
    surfaceContainerHigh = Website.Button,
    surfaceContainerHighest = Website.Button,
    inverseSurface = Website.Foreground,
    inverseOnSurface = Website.Background,
    inversePrimary = Color(0xFF8A5A00),
    outline = Website.Line,
    outlineVariant = Website.Line,
)

/**
 * Rahmen für die Oberfläche. Mit [dynamicColors] kommen die Farben vom Gerät (Material You, immer die
 * dunkle Palette – die App ist dunkel gestaltet), sonst von der Website. Wechselt das Hintergrundbild,
 * baut das System die Oberfläche neu auf und die Palette wird neu gelesen.
 */
@Composable
fun KiPodcastTheme(dynamicColors: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val device = remember(dynamicColors, configuration) { if (dynamicColors) dynamicDarkColorScheme(context) else null }
    Brand.adopt(device)
    MaterialTheme(colorScheme = device ?: WebsiteColors, content = content)
}

/** Karte wie auf der Website: dunkle Fläche mit feiner Linie und runden Ecken. */
@Composable
fun BrandCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        color = Brand.Card,
        contentColor = Brand.Foreground,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Brand.Line),
        content = content,
    )
}

/** Runder Knopf im Stil der Website; [selected] färbt Rand und Schrift orange. */
@Composable
fun Pill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
) {
    val shape = RoundedCornerShape(50)
    Surface(
        modifier = modifier.clip(shape).clickable(role = Role.Button, onClick = onClick),
        color = Brand.Pill,
        contentColor = if (selected) Brand.Accent else Brand.Foreground,
        shape = shape,
        border = BorderStroke(1.dp, if (selected) Brand.Accent else Brand.Line),
    ) {
        Box(Modifier.padding(contentPadding)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
    }
}

/** `2026-12` wird „Dezember 2026“ in der gewünschten Sprache. */
fun monthTitle(key: String, locale: Locale): String {
    val year = key.take(4)
    val month = key.drop(5).toIntOrNull()?.takeIf { it in 1..12 } ?: return key
    return Month.of(month).getDisplayName(TextStyle.FULL_STANDALONE, locale) + " " + year
}
