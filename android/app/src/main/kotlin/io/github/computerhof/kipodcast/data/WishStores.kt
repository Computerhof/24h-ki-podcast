package io.github.computerhof.kipodcast.data

import io.github.computerhof.kipodcast.core.AccessKey
import io.github.computerhof.kipodcast.core.WishBook
import io.github.computerhof.kipodcast.core.WishStore
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.time.LocalDate
import java.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Schreibt erst daneben und benennt dann um: Unter dem Zielnamen liegt nie eine halbe Datei. */
@Throws(IOException::class)
private fun File.replaceText(text: String) {
    parentFile?.mkdirs()
    val temp = File(parentFile, "$name.tmp")
    try {
        temp.writeText(text)
        if (!temp.renameTo(this)) throw IOException("Datei lässt sich nicht speichern")
    } finally {
        temp.delete()
    }
}

/** Die Wünsche als Datei. Sie enthält nur Folge, Kapitel und Stand. */
class FileWishStore(private val file: File) : WishStore {
    private val state = MutableStateFlow(
        try {
            if (file.exists()) WishBook.decode(file.readText()) else WishBook()
        } catch (e: IOException) {
            WishBook()
        },
    )
    val books: StateFlow<WishBook> = state.asStateFlow()
    override val book: WishBook get() = state.value

    @Synchronized
    override fun update(change: (WishBook) -> WishBook): WishBook {
        val next = change(state.value)
        if (next != state.value) {
            state.value = next
            try {
                file.replaceText(next.encode())
            } catch (e: IOException) {
                // Der Stand gilt dann bis zum Ende des Prozesses; der nächste Abgleich stellt ihn wieder her.
            }
        }
        return next
    }
}

/** Ist ein Schlüssel gespeichert, und bis wann gilt er? [expires] fehlt, wenn GitHub kein Datum nennt. */
data class KeyStatus(val present: Boolean, val expires: LocalDate? = null)

interface AccessKeyStore {
    val status: StateFlow<KeyStatus>

    /** Der Schlüssel; `null`, wenn keiner da ist oder er sich nicht entschlüsseln lässt. */
    fun load(): AccessKey?

    /** @return `false`, wenn er sich nicht sicher speichern ließ; dann bleibt alles, wie es war. */
    fun save(key: AccessKey, expires: LocalDate?): Boolean
    fun clear()
}

/** Ver- und Entschlüsseln mit einem Schlüssel, der das Gerät nicht verlässt. */
interface SecretBox {
    @Throws(GeneralSecurityException::class)
    fun seal(plain: ByteArray): ByteArray

    @Throws(GeneralSecurityException::class)
    fun open(sealed: ByteArray): ByteArray

    /** Vergisst den Geräteschlüssel; früher Verschlüsseltes ist danach unlesbar. */
    fun forget()
}

/** Datei mit zwei Zeilen: Ablaufdatum im Klartext (für die Anzeige) und der verschlüsselte Schlüssel. */
class EncryptedAccessKeyStore(private val file: File, private val box: SecretBox) : AccessKeyStore {
    private val state = MutableStateFlow(readStatus())
    override val status: StateFlow<KeyStatus> = state.asStateFlow()

    private fun lines(): List<String>? = try {
        if (file.exists()) file.readLines() else null
    } catch (e: IOException) {
        null
    }

    private fun readStatus(): KeyStatus {
        val lines = lines() ?: return KeyStatus(present = false)
        return KeyStatus(present = true, expires = AccessKey.parseExpiry(lines.firstOrNull()))
    }

    override fun load(): AccessKey? {
        val sealed = lines()?.getOrNull(1) ?: return null
        val plain = try {
            box.open(Base64.getDecoder().decode(sealed)).toString(Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            return null
        } catch (e: ProviderException) {
            return null
        } catch (e: IOException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        return (AccessKey.check(plain) as? AccessKey.Check.Valid)?.key
    }

    override fun save(key: AccessKey, expires: LocalDate?): Boolean {
        val saved = try {
            val sealed = Base64.getEncoder().encodeToString(box.seal(key.reveal().toByteArray(Charsets.UTF_8)))
            file.replaceText((expires?.toString() ?: "-") + "\n" + sealed)
            true
        } catch (e: GeneralSecurityException) {
            false
        } catch (e: ProviderException) {
            false
        } catch (e: IOException) {
            false
        }
        state.value = readStatus()
        return saved
    }

    override fun clear() {
        file.delete()
        box.forget()
        state.value = readStatus()
    }
}
