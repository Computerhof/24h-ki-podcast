package io.github.computerhof.kipodcast.core

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Erfundener Schlüssel; zusammengesetzt, damit nirgends etwas steht, was wie ein echter aussieht. */
val TEST_KEY_TEXT: String = "github_pat_" + "TESTSCHLUESSEL".repeat(3)
val TEST_KEY: AccessKey = (AccessKey.check(TEST_KEY_TEXT) as AccessKey.Check.Valid).key

/** Nachgebauter Briefkasten auf 127.0.0.1: gerade so viel GitHub-API, wie die App benutzt. */
class FakeGitHub : AutoCloseable {
    data class Comment(val id: Long, val user: Long, val body: String, val reactions: Map<String, Int> = emptyMap())
    class Request(val method: String, val path: String, val authorization: String?, val body: String)
    class Reply(val status: Int, val body: String = "", val headers: Map<String, String> = emptyMap())

    val comments = CopyOnWriteArrayList<Comment>()
    val requests = CopyOnWriteArrayList<Request>()
    var expiry: String? = "2027-12-31 10:00:00 UTC"

    /** Ersetzt die Antwort; `null` = wie üblich. */
    var intercept: (Request) -> Reply? = { null }

    /** Führt das nächste Schreiben aus, antwortet aber nicht mehr – wie eine abgerissene Verbindung. */
    var dropNextPostReply = false
    private var nextId = 1000L

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0).apply {
        createContext("/") { exchange -> handle(exchange) }
        start()
    }
    val endpoint = "http://127.0.0.1:${server.address.port}"
    val mailbox = GitHubWishMailbox("Test", endpoint)

    fun add(body: String, user: Long = OWNER, vararg reactions: String): Comment =
        Comment(nextId++, user, body, reactions.associateWith { 1 }).also { comments += it }

    fun react(reaction: String) = comments.replaceAll { it.copy(reactions = it.reactions + (reaction to 1)) }

    fun sent(method: String) = requests.filter { it.method == method }

    private fun handle(exchange: HttpExchange) {
        val request = Request(
            exchange.requestMethod,
            exchange.requestURI.toString(),
            exchange.requestHeaders.getFirst("Authorization"),
            exchange.requestBody.readBytes().toString(Charsets.UTF_8),
        )
        requests += request
        val reply = intercept(request) ?: answer(request)
        if (request.method == "POST" && dropNextPostReply) {
            dropNextPostReply = false
            exchange.close()
            return
        }
        expiry?.let { exchange.responseHeaders.add("github-authentication-token-expiration", it) }
        reply.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
        val bytes = reply.body.toByteArray()
        exchange.sendResponseHeaders(reply.status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) exchange.responseBody.write(bytes)
        exchange.close()
    }

    private fun answer(request: Request): Reply {
        if (request.authorization != "Bearer $TEST_KEY_TEXT") return Reply(401, """{"message":"Bad credentials"}""")
        val path = request.path.substringBefore('?')
        val query = request.path.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
        return when {
            request.method == "GET" && path == COMMENTS -> {
                val size = query["per_page"]?.toInt() ?: 30
                val page = query["page"]?.toInt() ?: 1
                Reply(200, comments.drop(size * (page - 1)).take(size).joinToString(",", "[", "]", transform = ::json))
            }
            request.method == "POST" && path == COMMENTS -> {
                val body = Json.parseToJsonElement(request.body).jsonObject.getValue("body").jsonPrimitive.content
                if (body.isEmpty()) Reply(422, """{"message":"Validation Failed"}""") else Reply(201, json(add(body)))
            }
            request.method == "DELETE" && path.startsWith("$COMMENT/") ->
                if (comments.removeIf { it.id == path.substringAfterLast('/').toLong() }) Reply(204) else Reply(404, "{}")
            request.method == "GET" && path == "/user" -> Reply(200, """{"login":"test","id":$OWNER}""")
            else -> Reply(404, """{"message":"Not Found"}""")
        }
    }

    private fun json(comment: Comment): String {
        val reactions = listOf("+1", "eyes", "rocket", "confused").joinToString(",") { "\"$it\":${comment.reactions[it] ?: 0}" }
        val body = comment.body.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
        return """{"id":${comment.id},"body":"$body","user":{"id":${comment.user}},"reactions":{"total_count":1,$reactions}}"""
    }

    override fun close() = server.stop(0)

    companion object {
        const val OWNER = 7L
        const val COMMENTS = "/repos/Computerhof/podcast-wuensche/issues/1/comments"
        const val COMMENT = "/repos/Computerhof/podcast-wuensche/issues/comments"
    }
}

class MemoryWishStore(override var book: WishBook = WishBook()) : WishStore {
    override fun update(change: (WishBook) -> WishBook): WishBook = change(book).also { book = it }
}
