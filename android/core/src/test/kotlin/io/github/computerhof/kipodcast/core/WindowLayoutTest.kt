package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowLayoutTest {
    @Test
    fun `Aussendisplay des Galaxy Flip ist kompakt`() {
        // 720 × 748 Pixel, je nach Anzeigegröße rund 330 × 340 oder 360 × 374 dp.
        assertEquals(PlayerLayout.COMPACT, WindowLayout.playerLayout(330f, 343f))
        assertEquals(PlayerLayout.COMPACT, WindowLayout.playerLayout(360f, 374f))
    }

    @Test
    fun `aufgeklapptes Telefon hochkant ist gestapelt`() {
        assertEquals(PlayerLayout.STACKED, WindowLayout.playerLayout(384f, 939f))
        assertEquals(PlayerLayout.STACKED, WindowLayout.playerLayout(360f, 640f))
        assertEquals(PlayerLayout.STACKED, WindowLayout.playerLayout(411f, 914f))
    }

    @Test
    fun `Telefon quer zeigt Steuerung und Inhalte nebeneinander`() {
        assertEquals(PlayerLayout.SIDE_BY_SIDE, WindowLayout.playerLayout(939f, 384f))
        assertEquals(PlayerLayout.SIDE_BY_SIDE, WindowLayout.playerLayout(640f, 360f))
        // Tablet quer hat genug Höhe für die gestapelte Ansicht.
        assertEquals(PlayerLayout.STACKED, WindowLayout.playerLayout(1280f, 800f))
    }

    @Test
    fun `kleine Fenster im geteilten Bildschirm sind kompakt`() {
        assertEquals(PlayerLayout.COMPACT, WindowLayout.playerLayout(411f, 430f))
        assertEquals(PlayerLayout.COMPACT, WindowLayout.playerLayout(592f, 360f))
        // Sehr schmale Fenster ebenfalls, auch wenn sie hoch sind.
        assertEquals(PlayerLayout.COMPACT, WindowLayout.playerLayout(280f, 800f))
        assertEquals(PlayerLayout.STACKED, WindowLayout.playerLayout(320f, 480f))
    }

    @Test
    fun `halb aufgeklappt mit waagerechtem Knick ist Tabletop`() {
        // Galaxy Flip, Innendisplay 384 × 939 dp, Knick in der Mitte.
        assertEquals(PlayerLayout.TABLETOP, WindowLayout.playerLayout(384f, 939f, Fold(469f, 470f)))
    }

    @Test
    fun `Knick ohne genug Platz auf einer Seite wird uebergangen`() {
        // Zu wenig Platz über dem Knick.
        assertEquals(PlayerLayout.STACKED, WindowLayout.playerLayout(384f, 939f, Fold(150f, 151f)))
        // Zu wenig Platz darunter.
        assertEquals(PlayerLayout.STACKED, WindowLayout.playerLayout(384f, 939f, Fold(800f, 801f)))
        // Kleines Fenster mit Knick bleibt kompakt.
        assertEquals(PlayerLayout.COMPACT, WindowLayout.playerLayout(330f, 343f, Fold(170f, 171f)))
    }
}
