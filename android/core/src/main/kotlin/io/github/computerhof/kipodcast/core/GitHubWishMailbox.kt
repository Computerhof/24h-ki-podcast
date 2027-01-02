package io.github.computerhof.kipodcast.core

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpRetryException
import java.net.HttpURLConnection
import java.net.URI
import java.time.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Briefkasten im privaten Repository `podcast-wuensche`: Jeder Wunsch ist ein Kommentar am festen Eintrag Nr. 1,
 * die Rückmeldung eine Reaktion daran (eyes = eingeplant, rocket = erledigt, confused = ungültig). Es werden nur
 * Kommentare geschrieben und gelöscht, nie Einträge angelegt.
 *
 * Der Schlüssel geht ausschließlich an [API]; Weiterleitungen werden nicht verfolgt. [endpoint] lässt daneben nur
 * eine Adresse auf dem eigenen Gerät zu – für Tests gegen einen nachgebauten Server.
 */
class GitHubWishMailbox(private val userAgent: String, private val endpoint: String = API) : WishMailbox {
    init {
        require(endpoint == API || isLoopback(endpoint)) { "Nur $API ist erlaubt" }
    }

    override fun check(key: AccessKey): LocalDate? {
        val read = request("GET", "$COMMENTS?per_page=1", key)
        read.requireSuccess()
        // Ob der Schlüssel schreiben darf, sagt GitHub nur beim Schreiben. Ein leerer Kommentar wird nie angelegt:
        // Mit Schreibrecht lehnt GitHub ihn als unvollständig ab (422), ohne Schreibrecht mit 403.
        val probe = request("POST", COMMENTS, key, commentBody(""))
        when {
            probe.status == UNPROCESSABLE -> Unit
            probe.status in 200..299 -> delete(key, (parse(probe.text) as? JsonObject).long("id"))
            else -> probe.requireSuccess()
        }
        return read.expiry
    }

    override fun list(key: AccessKey): List<MailboxWish> {
        val wishes = ArrayList<MailboxWish>()
        for (page in 1..MAX_PAGES) {
            val response = request("GET", "$COMMENTS?per_page=$PAGE_SIZE&page=$page", key)
            response.requireSuccess()
            val comments = parse(response.text) as? JsonArray ?: throw MailboxException(MailboxProblem.UNEXPECTED)
            comments.mapNotNullTo(wishes, ::mailboxWish)
            if (comments.size < PAGE_SIZE) return wishes
        }
        // Lieber abbrechen als mit einer unvollständigen Liste etwas doppelt senden.
        throw MailboxException(MailboxProblem.UNEXPECTED)
    }

    override fun send(key: AccessKey, wish: TopicWish): MailboxWish {
        val response = request("POST", COMMENTS, key, commentBody(wish.encode()))
        response.requireSuccess()
        return mailboxWish(parse(response.text))?.takeIf { it.wish == wish }
            ?: throw MailboxException(MailboxProblem.UNEXPECTED, response.status)
    }

    override fun ownerId(key: AccessKey): Long {
        val response = request("GET", "/user", key)
        response.requireSuccess()
        return (parse(response.text) as? JsonObject).long("id")
    }

    override fun delete(key: AccessKey, id: Long) {
        val response = request("DELETE", "$COMMENT/$id", key)
        if (response.status != HttpURLConnection.HTTP_NOT_FOUND && response.status != HttpURLConnection.HTTP_GONE) {
            response.requireSuccess()
        }
    }

    // ---------- Antworten ----------

    private fun commentBody(text: String): String = JsonObject(mapOf("body" to JsonPrimitive(text))).toString()

    /** Ein Kommentar als Wunsch; `null`, wenn er keiner ist. */
    private fun mailboxWish(element: JsonElement): MailboxWish? {
        val comment = element as? JsonObject ?: throw MailboxException(MailboxProblem.UNEXPECTED)
        val wish = (comment["body"] as? JsonPrimitive)?.let { TopicWish.parse(it.content) } ?: return null
        // Ohne Angabe der Reaktionen wäre unklar, ob der Wunsch schon eingeplant ist.
        val reactions = comment["reactions"] as? JsonObject ?: throw MailboxException(MailboxProblem.UNEXPECTED)
        fun has(reaction: String) = ((reactions[reaction] as? JsonPrimitive)?.longOrNull ?: 0) > 0
        val progress = when {
            has("rocket") -> WishProgress.DONE
            has("eyes") -> WishProgress.PLANNED
            has("confused") -> WishProgress.REJECTED
            else -> WishProgress.OPEN
        }
        return MailboxWish(comment.long("id"), (comment["user"] as? JsonObject).long("id"), wish, progress)
    }

    private fun parse(text: String): JsonElement = try {
        Json.parseToJsonElement(text)
    } catch (e: SerializationException) {
        throw MailboxException(MailboxProblem.UNEXPECTED)
    }

    private fun JsonObject?.long(key: String): Long =
        (this?.get(key) as? JsonPrimitive)?.longOrNull ?: throw MailboxException(MailboxProblem.UNEXPECTED)

    // ---------- HTTP ----------

    private class Response(val status: Int, val text: String, val expiry: LocalDate?, val rateLimited: Boolean) {
        fun requireSuccess() {
            val problem = when {
                status in 200..299 -> return
                rateLimited || status == HttpURLConnection.HTTP_CLIENT_TIMEOUT || status >= 500 -> MailboxProblem.TEMPORARY
                status == HttpURLConnection.HTTP_UNAUTHORIZED -> MailboxProblem.UNAUTHORIZED
                // Ein privates Repository, das der Schlüssel nicht sehen darf, meldet GitHub als „nicht gefunden“.
                status == HttpURLConnection.HTTP_FORBIDDEN || status == HttpURLConnection.HTTP_NOT_FOUND ->
                    MailboxProblem.FORBIDDEN
                else -> MailboxProblem.UNEXPECTED
            }
            throw MailboxException(problem, status)
        }
    }

    private fun request(method: String, path: String, key: AccessKey, body: String? = null): Response {
        val connection = URI(endpoint + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Authorization", "Bearer " + key.reveal())
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", userAgent)
            if (body != null) {
                val bytes = body.toByteArray(Charsets.UTF_8)
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.doOutput = true
                // Mit fester Länge wiederholt die HTTP-Bibliothek die Anfrage nicht von sich aus.
                connection.setFixedLengthStreamingMode(bytes.size)
                connection.outputStream.use { it.write(bytes) }
            }
            val status = try {
                connection.responseCode
            } catch (e: HttpRetryException) {
                return Response(e.responseCode(), "", expiry = null, rateLimited = false)
            }
            if (status < 0) throw MailboxException(MailboxProblem.TEMPORARY)
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val text = stream?.use(::readText).orEmpty()
            return Response(
                status = status,
                text = text,
                expiry = AccessKey.parseExpiry(connection.getHeaderField("github-authentication-token-expiration")),
                rateLimited = status == TOO_MANY_REQUESTS || status == HttpURLConnection.HTTP_FORBIDDEN && (
                    connection.getHeaderField("Retry-After") != null ||
                        connection.getHeaderField("x-ratelimit-remaining") == "0" ||
                        text.contains("rate limit", ignoreCase = true)
                    ),
            )
        } catch (e: MailboxException) {
            throw e
        } catch (e: IOException) {
            // Ohne die Ursache: Ihre Meldung kann Teile der Anfrage enthalten.
            throw MailboxException(MailboxProblem.TEMPORARY)
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return out.toString(Charsets.UTF_8.name())
            if (out.size() + read > MAX_RESPONSE_BYTES) throw MailboxException(MailboxProblem.UNEXPECTED)
            out.write(buffer, 0, read)
        }
    }

    companion object {
        const val API = "https://api.github.com"

        /** Der feste Eintrag Nr. 1; andere werden weder gelesen noch angelegt. */
        private const val COMMENTS = "/repos/Computerhof/podcast-wuensche/issues/1/comments"
        private const val COMMENT = "/repos/Computerhof/podcast-wuensche/issues/comments"

        private const val PAGE_SIZE = 100
        private const val MAX_PAGES = 50
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val UNPROCESSABLE = 422
        private const val TOO_MANY_REQUESTS = 429

        private val loopback = Regex("http://127\\.0\\.0\\.1:\\d{1,5}")

        /** Adresse auf dem eigenen Gerät (nachgebauter Server in Tests)? */
        fun isLoopback(endpoint: String): Boolean = loopback.matches(endpoint)
    }
}
