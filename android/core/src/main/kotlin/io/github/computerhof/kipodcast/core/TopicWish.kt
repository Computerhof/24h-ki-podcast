package io.github.computerhof.kipodcast.core

import java.time.DateTimeException
import java.time.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Ein Themenwunsch („Mehr dazu“): Kapitel [kapitel] der Folge [folge] soll in der nächsten Folge vertieft werden.
 * [kapitel] ist die Stelle in `chapters/<folge>.json`, gezählt ab 0; das Intro (0) ist kein Wunsch.
 *
 * Das Format ist ein Vertrag mit dem Nachtlauf, der die Wünsche abholt: genau diese drei Felder, kein freier Text.
 */
data class TopicWish(val folge: String, val kapitel: Int) {
    init {
        require(isDate(folge)) { "folge muss JJJJ-MM-TT sein" }
        require(kapitel >= 1) { "kapitel muss mindestens 1 sein" }
    }

    /** Text des Kommentars im Briefkasten. */
    fun encode(): String = """{"v":$VERSION,"folge":"$folge","kapitel":$kapitel}"""

    companion object {
        private const val VERSION = 1
        private val fields = setOf("v", "folge", "kapitel")
        private val datePattern = Regex("\\d{4}-\\d{2}-\\d{2}")
        private val chapterPattern = Regex("[1-9]\\d{0,3}")

        internal fun isDate(text: String): Boolean = datePattern.matches(text) &&
            try {
                LocalDate.parse(text)
                true
            } catch (e: DateTimeException) {
                false
            }

        /** Liest einen Kommentar; `null`, wenn er nicht genau dem Vertrag entspricht. */
        fun parse(text: String): TopicWish? {
            val root = try {
                Json.parseToJsonElement(text) as? JsonObject
            } catch (e: SerializationException) {
                null
            } ?: return null
            if (root.keys != fields) return null
            val version = root["v"] as? JsonPrimitive ?: return null
            val folge = root["folge"] as? JsonPrimitive ?: return null
            val kapitel = root["kapitel"] as? JsonPrimitive ?: return null
            if (version.isString || version.content != VERSION.toString()) return null
            if (!folge.isString || !isDate(folge.content)) return null
            if (kapitel.isString || !chapterPattern.matches(kapitel.content)) return null
            return TopicWish(folge.content, kapitel.content.toInt())
        }

        /** Einleitung und Ausblick sind keine Themen; der Nachtlauf weist sie ab. */
        private val noTopic = listOf("Ausblick", "Intro")

        /** Der Wunsch zum Kapitel [index] der Folge; `null`, wenn es dafür keinen Knopf gibt. */
        fun of(episode: Episode, index: Int): TopicWish? {
            val title = episode.chapters.getOrNull(index)?.title?.trim() ?: return null
            if (index < 1 || title.isEmpty() || !isDate(episode.id)) return null
            if (noTopic.any { title.startsWith(it, ignoreCase = true) }) return null
            return TopicWish(episode.id, index)
        }
    }
}
