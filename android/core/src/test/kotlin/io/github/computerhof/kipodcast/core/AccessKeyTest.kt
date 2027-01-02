package io.github.computerhof.kipodcast.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessKeyTest {
    private fun rejection(input: String): KeyRejection? = (AccessKey.check(input) as? AccessKey.Check.Rejected)?.reason

    @Test
    fun `nur fein abgestufte Schlüssel werden angenommen`() {
        assertNull(rejection(TEST_KEY_TEXT))
        assertNull("Leerraum vom Kopieren stört nicht", rejection("  $TEST_KEY_TEXT\n"))
        assertEquals(KeyRejection.EMPTY, rejection("  "))
        for (prefix in listOf("ghp_", "gho_", "ghu_", "ghs_", "ghr_")) {
            assertEquals(prefix, KeyRejection.CLASSIC, rejection(prefix + "A".repeat(36)))
        }
        assertEquals("alte Form", KeyRejection.CLASSIC, rejection("0123456789abcdef".repeat(3).take(40)))
        assertEquals(KeyRejection.NOT_A_KEY, rejection("mein-passwort"))
        assertEquals(KeyRejection.NOT_A_KEY, rejection("x$TEST_KEY_TEXT"))
    }

    @Test
    fun `unerlaubte Zeichen kommen nie in den Kopf einer Anfrage`() {
        for (text in listOf("$TEST_KEY_TEXT\r\nX: y", "$TEST_KEY_TEXT ä", "github_pat_kurz", TEST_KEY_TEXT + "A".repeat(300))) {
            assertEquals(KeyRejection.MALFORMED, rejection(text))
        }
    }

    @Test
    fun `der Schlüssel verrät sich nicht als Text`() {
        val check = AccessKey.check(TEST_KEY_TEXT)
        for (text in listOf(TEST_KEY.toString(), "$check", listOf(TEST_KEY).toString())) assertFalse(text, "TEST" in text)
        assertTrue(TEST_KEY.reveal() == TEST_KEY_TEXT)
    }

    @Test
    fun `Ablaufdatum aus der Antwort von GitHub`() {
        assertEquals(LocalDate.of(2027, 12, 31), AccessKey.parseExpiry("2027-12-31 10:00:00 UTC"))
        assertEquals(LocalDate.of(2027, 12, 31), AccessKey.parseExpiry("2027-12-31 10:00:00 +0200"))
        for (text in listOf(null, "", "bald", "31.12.2027")) assertNull(text, AccessKey.parseExpiry(text))
    }
}
