package rtok.http.server.ktor

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.writeStringUtf8
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import rtok.http.HttpRequest
import rtok.http.HttpSettings
import rtok.http.ktor.KtorHttp
import rtok.http.server.ServerRequest
import rtok.http.server.ServerResponse
import rtok.http.server.WsHandler
import rtok.http.server.WsSocket
import kotlin.concurrent.AtomicInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val STALL_WAIT_MS = 5_000L

// Kotlin/Native runBlocking may publish completion before its cross-worker wakeup is queued.
// Keep the server on a managed dispatcher instead of terminating a disposable Worker after each test.
private fun <T> withServer(
    serve: (stop: () -> Boolean, onBound: (String) -> Unit) -> Unit,
    body: suspend (String, Job) -> T,
): T =
    runBlocking {
        val bound = CompletableDeferred<String>()
        val stop = AtomicInt(0)
        val server = launch(Dispatchers.IO) { serve({ stop.value != 0 }, { bound.complete(it) }) }
        try {
            body(withTimeout(STALL_WAIT_MS) { bound.await() }, server)
        } finally {
            stop.value = 1
            withContext(NonCancellable) { server.join() }
        }
    }

class KtorHttpServerTest {
    @Test fun fixtureStopsAfterBodyFailure() {
        val stopped = AtomicInt(0)
        val failure =
            assertFailsWith<IllegalStateException> {
                withServer({ stop, bound ->
                    try {
                        KtorHttpServer.serveBlocking("127.0.0.1", 0, { ServerResponse(200) }, stop = stop, onBound = bound)
                    } finally {
                        stopped.value = 1
                    }
                }) { host, _ ->
                    KtorHttp(HttpSettings()).use { assertEquals(200, it.post(HttpRequest("http://$host/x")).status) }
                    error("fixture body failed")
                }
            }
        assertEquals("fixture body failed", failure.message)
        assertEquals(1, stopped.value, "server must have stopped before the test returns")
    }

    @Test fun fixturePropagatesServerFailureBeforeBind() {
        val failure =
            assertFailsWith<IllegalStateException> {
                withServer({ _, _ -> error("fixture startup failed") }) { _, _ -> error("body must not run before binding") }
            }
        assertEquals("fixture startup failed", failure.message)
    }

    @Test fun servesTheHandlersAnswerAndStops() {
        withServer({ stop, bound ->
            KtorHttpServer.serveBlocking(
                "127.0.0.1",
                0,
                { req -> ServerResponse(201, listOf("Content-Type" to "text/plain", "X-Echo" to req.method), req.body + req.path.encodeToByteArray()) },
                maxBody = 8,
                stop = stop,
                onBound = bound,
            )
        }) { host, _ ->
            KtorHttp(HttpSettings()).use { client ->
                val ok = client.post(HttpRequest("http://$host/x", body = "hi".encodeToByteArray()))
                assertEquals(201, ok.status)
                assertEquals("hi/x", ok.text())
                assertEquals(413, client.post(HttpRequest("http://$host/x", body = ByteArray(9))).status)
            }
        }
    }

    @Test fun aClientStalledMidBodyDoesNotHoldUpOthers() {
        withServer({ stop, bound ->
            KtorHttpServer.serveBlocking("127.0.0.1", 0, { ServerResponse(200) }, stop = stop, onBound = bound)
        }) { address, _ ->
            val (host, port) = address.split(':').let { it[0] to it[1].toInt() }
            val selector = SelectorManager(Dispatchers.Default)
            try {
                val stalled = aSocket(selector).tcp().connect(host, port)
                try {
                    stalled.openWriteChannel(autoFlush = true).writeStringUtf8("POST /slow HTTP/1.1\r\nHost: x\r\nContent-Length: 5\r\n\r\nh")
                    val other = withTimeoutOrNull(STALL_WAIT_MS) { KtorHttp(HttpSettings()).use { it.post(HttpRequest("http://$address/x")).status } }
                    assertEquals(200, other, "a request waited on a body that never came")
                } finally {
                    stalled.close()
                }
            } finally {
                selector.close()
            }
        }
    }

    // Ktor's hook stops the server without telling `stop`: `rtok web` used to outlive its listener this way.
    @Test fun sigtermEndsTheWait() {
        withServer({ stop, bound ->
            KtorHttpServer.serveBlocking("127.0.0.1", 0, { ServerResponse(200) }, stop = stop, onBound = bound)
        }) { _, server ->
            platform.posix.raise(platform.posix.SIGTERM)
            val ended =
                withTimeoutOrNull(STALL_WAIT_MS) {
                    server.join()
                    true
                } == true
            // The fixture requests shutdown in finally even when the signal did not stop it.
            assertTrue(ended, "serveBlocking still waits after SIGTERM")
        }
    }

    @Test fun websocketRoutesAreAdmittedThenEcho() {
        val echo =
            object : WsHandler {
                override fun admit(req: ServerRequest) = if (req.query == "ok=1") null else 401

                override suspend fun run(socket: WsSocket) {
                    while (true) socket.send("echo:" + (socket.receive() ?: break))
                }
            }
        withServer({ stop, bound ->
            KtorHttpServer.serveBlocking(
                "127.0.0.1",
                0,
                { ServerResponse(200) },
                stop = stop,
                onBound = bound,
                websockets = mapOf("/ws" to echo),
            )
        }) { host, _ ->
            val client = HttpClient(CIO) { install(WebSockets) }
            try {
                client.webSocket("ws://$host/ws?ok=1") {
                    send(Frame.Text("hi"))
                    assertEquals("echo:hi", (incoming.receive() as Frame.Text).readText())
                }
                val refused = runCatching { client.webSocket("ws://$host/ws") { incoming.receive() } }
                assertEquals(true, refused.isFailure)
            } finally {
                client.close()
            }
            KtorHttp(HttpSettings()).use { c -> assertEquals(200, c.post(HttpRequest("http://$host/x")).status) }
        }
    }
}

/** The additive streaming APIs: concurrent handler, chunked body, streaming client without redirects. */
class KtorStreamingTest {
    private fun <T> serving(
        handler: rtok.http.server.StreamingHandler,
        body: suspend (String) -> T,
    ): T =
        withServer({ stop, bound ->
            KtorHttpServer.serveStreaming("127.0.0.1", 0, handler, maxBody = 8, stop = stop, onBound = bound)
        }) { host, _ -> body(host) }

    @Test fun chunksArriveInOrderAndCallsOverlap() {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val handler =
            rtok.http.server.StreamingHandler { req, peer ->
                if (req.path == "/release") {
                    gate.complete(Unit)
                    rtok.http.server.StreamingResponse(200, listOf("Content-Type" to "text/plain"), { it.write("ok:$peer".encodeToByteArray()) })
                } else {
                    rtok.http.server.StreamingResponse(200, listOf("Content-Type" to "text/event-stream", "X-Lane" to "bulk")) { sink ->
                        sink.write("data: 1\n\n".encodeToByteArray())
                        gate.await() // only a second, concurrent call can release this one
                        sink.write("data: 2\n\n".encodeToByteArray())
                    }
                }
            }
        serving(handler) { host ->
            KtorHttp(HttpSettings()).use { client ->
                kotlinx.coroutines.coroutineScope {
                    val chunks = mutableListOf<String>()
                    val streamed =
                        async {
                            client.stream("GET", HttpRequest("http://$host/sse")) { r ->
                                assertEquals("bulk", r.header("x-lane"))
                                while (true) chunks += (r.read() ?: break).decodeToString()
                                r.status
                            }
                        }
                    val release = client.request("POST", HttpRequest("http://$host/release"))
                    assertEquals("ok:127.0.0.1", release.text())
                    assertEquals(200, streamed.await())
                    assertEquals("data: 1\n\ndata: 2\n\n", chunks.joinToString(""))
                }
            }
        }
    }

    @Test fun anOversizedBodyIs413AndRedirectsAreNotFollowed() {
        val handler = rtok.http.server.StreamingHandler { _, _ -> rtok.http.server.StreamingResponse(302, listOf("Location" to "/elsewhere")) }
        serving(handler) { host ->
            KtorHttp(HttpSettings()).use { client ->
                assertEquals(413, client.stream("PUT", HttpRequest("http://$host/x", body = ByteArray(9))) { it.status })
                assertEquals("/elsewhere", client.stream("DELETE", HttpRequest("http://$host/x")) { it.header("location") })
            }
        }
    }

    @Test fun aMalformedContentTypeStillStreamsTheBody() {
        val handler =
            rtok.http.server.StreamingHandler { _, _ ->
                rtok.http.server.StreamingResponse(200, listOf("Content-Type" to "no-slash")) { it.write("body".encodeToByteArray()) }
            }
        serving(handler) { host ->
            KtorHttp(HttpSettings()).use { client ->
                val got = client.request("GET", HttpRequest("http://$host/x"))
                assertEquals(200, got.status)
                assertEquals("body", got.text())
            }
        }
    }
}
