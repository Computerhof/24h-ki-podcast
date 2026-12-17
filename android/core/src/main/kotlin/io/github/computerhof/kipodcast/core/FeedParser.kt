package io.github.computerhof.kipodcast.core

import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

/**
 * Liest `feed.xml` (RSS) als Ersatz, falls `index.json` nicht erreichbar ist.
 * Der Feed kennt keine Kapitel-Zeiten; solche Folgen haben nur ein Kapitel.
 */
object FeedParser {
    private val isoDate = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun parse(xml: String): List<Episode> {
        val document = try {
            val factory = DocumentBuilderFactory.newInstance()
            // Keine DTDs/externen Entitäten zulassen; nicht jede Plattform kennt jedes Merkmal.
            for (feature in listOf(
                "http://apache.org/xml/features/disallow-doctype-decl" to true,
                "http://xml.org/sax/features/external-general-entities" to false,
                "http://xml.org/sax/features/external-parameter-entities" to false,
            )) {
                try {
                    factory.setFeature(feature.first, feature.second)
                } catch (_: Exception) {
                }
            }
            try {
                factory.isExpandEntityReferences = false
            } catch (_: Exception) {
            }
            factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
        } catch (e: Exception) {
            throw PodcastFormatException("feed.xml lässt sich nicht lesen", e)
        }
        val items = document.getElementsByTagName("item")
        val episodes = ArrayList<Episode>()
        for (i in 0 until items.length) {
            val item = items.item(i) as? Element ?: continue
            episode(item)?.let { episodes += it }
        }
        return PodcastJson.normalize(episodes)
    }

    private fun episode(item: Element): Episode? {
        val audio = item.first("enclosure")?.getAttribute("url").orEmpty()
        if (audio.isBlank()) return null
        val id = sequenceOf(item.text("guid"), item.text("link"), audio)
            .mapNotNull { isoDate.find(it)?.value }
            .firstOrNull() ?: return null
        val title = item.text("title")
        // Titel im Feed: „<Datum> – <Themen>“
        val cut = title.indexOf(" – ")
        val nice = if (cut > 0) title.substring(0, cut) else title
        val topics = if (cut > 0) title.substring(cut + 3) else ""
        return Episode(
            id = id,
            nice = nice,
            short = shortDate(id),
            topics = topics,
            topicsFull = topics.split(" · ").map { it.trim() }.filter { it.isNotEmpty() },
            duration = duration(item.text("itunes:duration")),
            file = audio.substringAfterLast('/'),
            audio = audio,
            pub = item.text("pubDate").ifBlank { null },
            chaptersUrl = item.first("podcast:chapters")?.getAttribute("url")?.ifBlank { null },
        )
    }

    /** `hh:mm:ss`, `mm:ss` oder Sekunden. */
    internal fun duration(text: String): Double {
        val parts = text.trim().split(':').map { it.trim().toDoubleOrNull() ?: return 0.0 }
        return parts.fold(0.0) { total, part -> total * 60 + part }
    }

    /** `2026-12-17` wird „17.12.“ (ohne Wochentag, den kennt nur `index.json`). */
    private fun shortDate(id: String): String {
        val parts = id.split('-')
        return if (parts.size == 3) "${parts[2]}.${parts[1]}." else id
    }

    private fun Element.first(tag: String): Element? {
        val nodes = getElementsByTagName(tag)
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            if (node is Element && node.parentNode === this) return node
        }
        return null
    }

    private fun Element.text(tag: String): String = first(tag)?.textContent?.trim().orEmpty()
}
