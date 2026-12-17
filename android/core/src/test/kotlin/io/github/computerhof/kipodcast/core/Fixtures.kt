package io.github.computerhof.kipodcast.core

internal object Fixtures {
    fun text(name: String): String =
        requireNotNull(Fixtures::class.java.classLoader.getResourceAsStream(name)) { "Fixture $name fehlt" }
            .use { it.readBytes().toString(Charsets.UTF_8) }

    val defaultChapters = listOf(
        Chapter("Intro", 0.0),
        Chapter("Modelle", 100.0),
        Chapter("Hardware", 300.0),
        Chapter("Ausblick", 1100.0),
    )

    fun episode(id: String, duration: Double = 1200.0, chapters: List<Chapter> = defaultChapters) = Episode(
        id = id,
        nice = "Tag $id",
        short = id.takeLast(5),
        topics = "Thema $id",
        topicsFull = listOf("Thema $id"),
        duration = duration,
        audio = "https://example.invalid/$id.mp3",
        chapters = chapters,
    )
}
