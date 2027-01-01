package io.github.computerhof.kipodcast.data

import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Das Abspielen aus dem Zwischenspeicher darf nicht auf das Netz warten. Android Auto setzt über
 * `ensureLoaded()` fort; lief gleichzeitig ein Abruf der Folgenliste über ein langsames Netz, wartete das
 * Abspielen bis zu dessen Ende, und „Weiter“ in dieser Zeit ging verloren (App 0.5.5 und früher).
 */
class PodcastRepositoryTest {
    private val cacheDir: File = Files.createTempDirectory("kipodcast-test").toFile()

    @After
    fun cleanUp() {
        cacheDir.deleteRecursively()
    }

    /** Ein Abruf, der erst antwortet, wenn der Test es erlaubt – wie ein Netz mit schlechtem Empfang. */
    private class SlowSource : PodcastSource {
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val running = AtomicInteger()
        val maxRunning = AtomicInteger()

        override suspend fun fetch(path: String, etag: String?): Fetched? {
            maxRunning.accumulateAndGet(running.incrementAndGet(), ::maxOf)
            started.complete(Unit)
            try {
                release.await()
            } finally {
                running.decrementAndGet()
            }
            return null // unverändert seit dem letzten Abruf
        }

        override suspend fun download(url: String, target: File, onProgress: (Long, Long) -> Unit) {
            throw UnsupportedOperationException()
        }
    }

    private class MemorySettings : SettingsStore {
        private val state = MutableStateFlow(Settings())
        override val settings: StateFlow<Settings> = state
        override fun update(transform: (Settings) -> Settings) {
            state.value = transform(state.value)
        }
        override var lastSeenEpisodeId: String? = null
        override var lastCheckMs: Long = 0
        override var lastPlayedEpisodeId: String? = null
        override var notificationPromptHandled: Boolean = false
        override var languageDefaultApplied: Boolean = false
        private val etags = mutableMapOf<String, String?>()
        override fun etag(name: String): String? = etags[name]
        override fun setEtag(name: String, value: String?) {
            etags[name] = value
        }
    }

    @Test
    fun `der Zwischenspeicher ist lesbar, während die Folgenliste aus dem Netz kommt`() = runBlocking {
        val source = SlowSource()
        val repository = PodcastRepository(source, cacheDir, MemorySettings())
        val refresh = async(Dispatchers.Default) { repository.refresh() }
        withTimeout(5_000) { source.started.await() }

        val cached = withTimeoutOrNull(1_000) { repository.ensureLoaded() }

        source.release.complete(Unit)
        refresh.await()
        assertNotNull("ensureLoaded() wartete auf den laufenden Abruf der Folgenliste", cached)
    }

    @Test
    fun `zwei Abrufe der Folgenliste laufen nacheinander, nicht gleichzeitig`() = runBlocking {
        val source = SlowSource()
        val repository = PodcastRepository(source, cacheDir, MemorySettings())
        val first = async(Dispatchers.Default) { repository.refresh() }
        val second = async(Dispatchers.Default) { repository.refresh() }
        withTimeout(5_000) { source.started.await() }
        launch(Dispatchers.Default) { delay(300); source.release.complete(Unit) }

        assertFalse(first.await())
        assertFalse(second.await())
        assertEquals(1, source.maxRunning.get())
    }
}
