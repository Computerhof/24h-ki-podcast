package io.github.computerhof.kipodcast.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

/** Liest die JSON-Dateien der Podcast-Seite (`index.json`, `folgen/<id>.json`, `suche.json`). */
object PodcastJson {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Liest `index.json`. Akzeptiert das Objekt `{version, episodes: […]}` und zur Sicherheit auch
     * eine nackte Liste von Folgen. Ergebnis: neueste Folge zuerst, ohne unbrauchbare Einträge.
     */
    fun parseIndex(text: String): List<Episode> {
        val root = parse(text)
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> root["episodes"] as? JsonArray
                ?: throw PodcastFormatException("index.json ohne Feld \"episodes\"")
            else -> throw PodcastFormatException("index.json hat ein unerwartetes Format")
        }
        val episodes = try {
            json.decodeFromJsonElement(ListSerializer(Episode.serializer()), array)
        } catch (e: SerializationException) {
            throw PodcastFormatException("index.json lässt sich nicht lesen", e)
        } catch (e: IllegalArgumentException) {
            throw PodcastFormatException("index.json lässt sich nicht lesen", e)
        }
        return normalize(episodes)
    }

    /** Kennungen landen in Dateinamen; erlaubt sind deshalb nur Buchstaben, Ziffern, Punkt, Strich. */
    private val safeId = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")

    /** Eine Folge ist nur brauchbar mit sicherer Kennung und einer Audio-Adresse über HTTPS. */
    fun isUsable(episode: Episode): Boolean =
        safeId.matches(episode.id) && episode.audio.startsWith("https://")

    /** Schreibt eine Liste von Folgen im Format von `index.json` (für den Zwischenspeicher). */
    fun encodeIndex(episodes: List<Episode>): String =
        """{"version":1,"episodes":""" + json.encodeToString(ListSerializer(Episode.serializer()), episodes) + "}"

    /** Sortiert, entfernt Doppelte und unbrauchbare Einträge und stellt mindestens ein Kapitel sicher. */
    fun normalize(episodes: List<Episode>): List<Episode> =
        episodes.asSequence()
            .filter(::isUsable)
            .distinctBy { it.id }
            .map { e ->
                val chapters = e.chapters.filter { it.start >= 0 }.sortedBy { it.start }
                e.copy(chapters = chapters.ifEmpty { listOf(Chapter(e.displayTitle, 0.0)) })
            }
            .sortedByDescending { it.id }
            .toList()

    /** Liest `folgen/<id>.json`. Sätze stehen dort als `[Startsekunde|null, "Text"]`. */
    fun parseDetails(text: String): EpisodeDetails {
        val root = parse(text) as? JsonObject
            ?: throw PodcastFormatException("Folgendatei hat ein unerwartetes Format")
        val chapters = (root["kapitel"] as? JsonArray).orEmpty().mapNotNull { chapter ->
            val obj = chapter as? JsonObject ?: return@mapNotNull null
            val paragraphs = (obj["paras"] as? JsonArray).orEmpty().mapNotNull { para ->
                (para as? JsonArray)?.mapNotNull(::sentence)?.takeIf { it.isNotEmpty() }
            }
            ScriptChapter(obj.string("title"), paragraphs)
        }
        return EpisodeDetails(
            id = root.string("id"),
            notesHtml = root.string("notes_html"),
            script = chapters,
        )
    }

    /** Liest `suche.json`: je Folge eine Liste von Suchtexten (Quellen, Stichworte). */
    fun parseSearchIndex(text: String): Map<String, List<String>> {
        val root = parse(text) as? JsonObject
            ?: throw PodcastFormatException("suche.json hat ein unerwartetes Format")
        return root.mapValues { (_, value) ->
            when (value) {
                is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
                is JsonPrimitive -> if (value.isString) listOf(value.content) else emptyList()
                else -> emptyList()
            }
        }
    }

    private fun sentence(element: JsonElement): Sentence? {
        // Regelfall: [t|null, "Satz"]. Ein nackter String gilt als Satz ohne Zeit.
        if (element is JsonPrimitive && element.isString) return Sentence(null, element.content)
        val pair = element as? JsonArray ?: return null
        val text = (pair.getOrNull(1) as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        val start = (pair.getOrNull(0) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull
        return Sentence(start?.takeIf { it >= 0 }, text)
    }

    private fun parse(text: String): JsonElement =
        try {
            json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            throw PodcastFormatException("Kein gültiges JSON", e)
        }

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
}
