package rtok.http.ktor

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.http.ContentType
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import rtok.http.HttpException
import rtok.http.HttpRequest
import rtok.http.HttpSettings
import rtok.http.StreamedResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WinHttpLoopbackTest {
    @Test
    fun streamsBeforeProducerCompletes() =
        runBlocking {
            withStreamServer { baseUrl, releaseTail ->
                KtorHttp(HttpSettings()).use { client ->
                    client.stream("GET", HttpRequest("$baseUrl/stream")) { response ->
                        assertEquals(200, response.status)
                        assertEquals("first", response.readText(5))
                        releaseTail.complete(Unit)
                        assertEquals("last", response.readText(4))
                        assertEquals(null, response.read())
                    }
                }
            }
        }

    @Test
    fun failsWithTransportTimeoutOnStalledResponseBody() =
        runBlocking {
            withStreamServer { baseUrl, _ ->
                val settings = HttpSettings(connectTimeoutMs = 3_000, requestTimeoutMs = 8_000, socketTimeoutMs = 1_000)
                KtorHttp(settings).use { client ->
                    val error =
                        assertFailsWith<HttpException> {
                            client.stream("GET", HttpRequest("$baseUrl/stream")) { response ->
                                assertEquals("first", response.readText(5))
                                response.read()
                            }
                        }
                    // WinHttp 3.6.0 maps ERROR_WINHTTP_TIMEOUT to ConnectTimeoutException in all phases.
                    assertTrue(
                        error.kind in setOf(HttpException.Kind.SocketTimeout, HttpException.Kind.ConnectTimeout),
                        "expected a transport timeout while reading a body, got ${error.kind}: ${error.message}",
                    )
                }
            }
        }

    @Test
    fun cancelsStalledReadWithoutBreakingAnotherRequest() =
        runBlocking {
            withStreamServer { baseUrl, releaseTail ->
                KtorHttp(HttpSettings()).use { client ->
                    val firstSeen = CompletableDeferred<Unit>()
                    val reading =
                        async {
                            client.stream("GET", HttpRequest("$baseUrl/stream")) { response ->
                                assertEquals("first", response.readText(5))
                                firstSeen.complete(Unit)
                                response.read()
                            }
                        }
                    firstSeen.await()
                    withTimeout(5_000) { reading.cancelAndJoin() }
                    assertTrue(reading.isCancelled)
                    releaseTail.complete(Unit)
                    assertEquals("ready", client.get(HttpRequest("$baseUrl/ready")).text())
                }
            }
        }

    @Test
    fun mapsSyntheticConnectTimeout() =
        runBlocking {
            val engine = MockEngine { throw ConnectTimeoutException("fixture") }
            KtorHttp(HttpSettings(), engine = engine).use { client ->
                val error = assertFailsWith<HttpException> { client.get(HttpRequest("http://127.0.0.1:1")) }
                assertEquals(HttpException.Kind.ConnectTimeout, error.kind)
            }
        }

    private suspend fun withStreamServer(block: suspend (String, CompletableDeferred<Unit>) -> Unit) {
        val allowTail = CompletableDeferred<Unit>()
        val server =
            embeddedServer(CIO, host = "127.0.0.1", port = 0) {
                routing {
                    get("/ready") { call.respondText("ready") }
                    get("/stream") {
                        call.respondBytesWriter(ContentType.Text.Plain) {
                            writeFully("first".encodeToByteArray())
                            flush()
                            allowTail.await()
                            writeFully("last".encodeToByteArray())
                        }
                    }
                }
            }.start(wait = false)
        try {
            withTimeout(20_000) {
                val port =
                    server.engine
                        .resolvedConnectors()
                        .single()
                        .port
                block("http://127.0.0.1:$port", allowTail)
            }
        } finally {
            allowTail.complete(Unit)
            server.stop(0, 1_000)
        }
    }

    private suspend fun StreamedResponse.readText(expectedBytes: Int): String {
        val bytes = ByteArray(expectedBytes)
        var offset = 0
        while (offset < expectedBytes) {
            val chunk = assertNotNull(read(), "response ended early")
            assertTrue(chunk.size <= expectedBytes - offset, "received the next protocol chunk too early")
            chunk.copyInto(bytes, destinationOffset = offset)
            offset += chunk.size
        }
        return bytes.decodeToString()
    }
}
