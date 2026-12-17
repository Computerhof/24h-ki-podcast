package io.github.computerhof.kipodcast.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextSearchTest {
    @Test
    fun `normalisiert Umlaute, Akzente und Eszett`() {
        assertEquals("zugangsbeschrankung", TextSearch.normalize("Zugangsbeschränkung"))
        assertEquals("poincare-vermutung", TextSearch.normalize("Poincaré-Vermutung"))
        assertEquals("strasse", TextSearch.normalize("Straße"))
        assertEquals("uberblick ol argern", TextSearch.normalize("ÜBERBLICK Öl Ärgern"))
    }

    @Test
    fun `zerlegt die Eingabe in Suchwoerter`() {
        assertEquals(listOf("nvidia", "china"), TextSearch.tokens("  Nvidia   China "))
        assertTrue(TextSearch.tokens("   ").isEmpty())
    }

    @Test
    fun `alle Suchwoerter muessen vorkommen`() {
        val haystack = TextSearch.normalize("Nvidia-Lieferstopp China, Poincaré-Vermutung")

        assertTrue(TextSearch.matches(haystack, TextSearch.tokens("poincare nvidia")))
        assertFalse(TextSearch.matches(haystack, TextSearch.tokens("nvidia intel")))
        assertTrue(TextSearch.matches(haystack, emptyList()))
    }

    @Test
    fun `Treffer werden auf den Originaltext zurueckgerechnet`() {
        // „ß“ wird zu zwei Zeichen; der Treffer muss trotzdem genau das Wort im Original markieren.
        val source = "Die Straße nach Überlingen"

        assertEquals(listOf(4..9), TextSearch.highlightRanges(source, listOf("strasse")))
        assertEquals(listOf(16..25), TextSearch.highlightRanges(source, listOf("uberlingen")))
        assertEquals("Straße", source.substring(4, 10))
    }

    @Test
    fun `mehrere Treffer werden zusammengefasst und kurze Woerter ignoriert`() {
        val source = "KI und KI-Chips, Chipsatz"

        // Der Bindestrich gehört zu keinem Treffer; „Chips“ und „Chipsatz“ treffen beide.
        assertEquals(listOf(0..1, 7..8, 10..14, 17..21), TextSearch.highlightRanges(source, listOf("ki", "chips")))
        // Direkt aneinandergrenzende Treffer werden ein Bereich.
        assertEquals(listOf(0..3), TextSearch.highlightRanges("KIKI", listOf("ki")))
        assertTrue(TextSearch.highlightRanges(source, listOf("k")).isEmpty())
        assertTrue(TextSearch.highlightRanges(source, listOf("gpu")).isEmpty())
    }

    @Test
    fun `Ausschnitt zeigt den Text um den ersten Treffer`() {
        val source = "a".repeat(200) + " Poincaré-Vermutung " + "b".repeat(200)

        val snippet = TextSearch.snippet(source, listOf("poincare"))!!

        assertTrue(snippet.leadingEllipsis)
        assertTrue(snippet.trailingEllipsis)
        assertEquals(160, snippet.text.length)
        assertEquals(listOf(60..67), snippet.highlights)
        assertEquals("Poincaré", snippet.text.substring(60, 68))
        assertNull(TextSearch.snippet(source, listOf("nichtda")))
        assertNull(TextSearch.snippet("", listOf("x")))
    }

    @Test
    fun `Ausschnitt am Textanfang hat keine Auslassungspunkte`() {
        val snippet = TextSearch.snippet("Gemini Titanium ist da.", listOf("gemini"))!!

        assertFalse(snippet.leadingEllipsis)
        assertFalse(snippet.trailingEllipsis)
        assertEquals("Gemini Titanium ist da.", snippet.text)
    }
}
