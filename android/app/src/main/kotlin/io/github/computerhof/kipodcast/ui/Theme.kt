package io.github.computerhof.kipodcast.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** Farben der Website (dunkles Design, Akzent Orange). */
object Brand {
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
    val Done = Color(0xFF6FCF97)
}

private val Colors = darkColorScheme(
    primary = Brand.Accent,
    onPrimary = Brand.OnAccent,
    primaryContainer = Color(0xFF3B2A0A),
    onPrimaryContainer = Brand.AccentLight,
    secondary = Brand.AccentLight,
    onSecondary = Brand.OnAccent,
    secondaryContainer = Color(0xFF3B2A0A),
    onSecondaryContainer = Brand.AccentLight,
    tertiary = Brand.AccentLight,
    onTertiary = Brand.OnAccent,
    background = Brand.Background,
    onBackground = Brand.Foreground,
    surface = Brand.Background,
    onSurface = Brand.Foreground,
    surfaceVariant = Brand.Card,
    onSurfaceVariant = Brand.Muted,
    surfaceContainerLowest = Brand.Background,
    surfaceContainerLow = Brand.Card,
    surfaceContainer = Brand.Card,
    surfaceContainerHigh = Brand.Button,
    surfaceContainerHighest = Brand.Button,
    inverseSurface = Brand.Foreground,
    inverseOnSurface = Brand.Background,
    inversePrimary = Color(0xFF8A5A00),
    outline = Brand.Line,
    outlineVariant = Brand.Line,
)

@Composable
fun KiPodcastTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, content = content)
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
