package rtok.http.ktor

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import rtok.http.HttpException
import rtok.http.HttpRequest
import rtok.http.HttpSettings
import rtok.http.StreamedResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WinHttpLoopbackTest {
    @Test
    fun streamsBeforeProducerCompletes() =
        runBlocking {
            withStreamServer { baseUrl, releaseTail ->
                KtorHttp(HttpSettings()).use { client ->
                    client.stream("GET", HttpRequest("$baseUrl/stream")) { response ->
                        assertEquals(HttpStatusCode.OK.value, response.status)
                        assertEquals(FIRST_CHUNK, response.readText(FIRST_CHUNK.length))
                        releaseTail.complete(Unit)
                        assertEquals(LAST_CHUNK, response.readText(LAST_CHUNK.length))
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
                    var firstReceived = false
                    val error =
                        assertFailsWith<HttpException> {
                            client.stream("GET", HttpRequest("$baseUrl/stream")) { response ->
                                assertEquals(FIRST_CHUNK, response.readText(FIRST_CHUNK.length))
                                firstReceived = true
                                response.read()
                            }
                        }
                    assertTrue(firstReceived, "transport timed out before delivering the first body bytes")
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
                    coroutineScope {
                        val firstSeen = CompletableDeferred<Unit>()
                        val reading =
                            async {
                                client.stream("GET", HttpRequest("$baseUrl/stream")) { response ->
                                    assertEquals(FIRST_CHUNK, response.readText(FIRST_CHUNK.length))
                                    firstSeen.complete(Unit)
                                    response.read()
                                }
                            }
                        firstSeen.await()
                        withTimeout(CANCEL_TIMEOUT_MS) { reading.cancelAndJoin() }
                        assertTrue(reading.isCancelled)
                        releaseTail.complete(Unit)
                        assertEquals("ready", client.get(HttpRequest("$baseUrl/ready")).text())
                    }
                }
            }
        }

    @Test
    fun restrictsNativeTimeoutCodeToBodyReadFailures() {
        val code = "Error 12002 (0x80072ee2)"
        assertTrue(hasWinHttpReadTimeoutCode("Failed to query data length: Localized timeout. $code"))
        assertTrue(hasWinHttpReadTimeoutCode("Failed to read response data: Localized timeout. $code"))
        assertFalse(hasWinHttpReadTimeoutCode("Failed to send request: Timeout. $code"))
        assertFalse(hasWinHttpReadTimeoutCode("Failed to query data length: $code. Error 12030 (0x80072efe)"))
        assertFalse(hasWinHttpReadTimeoutCode("Failed to query data length: Timeout. $code trailing"))
        assertTrue(hasWinHttpReadTimeoutCode("Failed to read response data: Перевищено час очікування. $code"))
        assertFalse(hasWinHttpReadTimeoutCode("Failed to read response data: Timeout. Error 12002 (0x80072efe)"))
        assertFalse(hasWinHttpReadTimeoutCode(null))
    }

    @Test
    fun failsWithSocketTimeoutOnDelayedHeadersUnderInfiniteRequestTimeout() =
        runBlocking {
            withStreamServer { baseUrl, _ ->
                val settings =
                    HttpSettings(
                        connectTimeoutMs = SLOW_CONNECT_TIMEOUT_MS,
                        requestTimeoutMs = Long.MAX_VALUE,
                        socketTimeoutMs = SLOW_SOCKET_TIMEOUT_MS,
                    )
                KtorHttp(settings).use { client ->
                    val error =
                        assertFailsWith<HttpException> {
                            client.stream("GET", HttpRequest("$baseUrl/slow-headers")) { it.read() }
                        }
                    assertEquals(HttpException.Kind.SocketTimeout, error.kind, "${error.message}")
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
                    get("/slow-headers") {
                        delay(SLOW_HEADER_DELAY_MS)
                        call.respondText("late")
                    }
                    get("/stream") {
                        call.respondBytesWriter(
                            ContentType.Application.OctetStream,
                            contentLength = FIRST_CHUNK.length.toLong() + LAST_CHUNK.length,
                        ) {
                            writeFully(FIRST_CHUNK.encodeToByteArray())
                            flush()
                            allowTail.await()
                            writeFully(LAST_CHUNK.encodeToByteArray())
                        }
                    }
                }
            }.start(wait = false)
        try {
            withTimeout(FIXTURE_TIMEOUT_MS) {
                val port =
                    server.engine
                        .resolvedConnectors()
                        .single()
                        .port
                block("http://127.0.0.1:$port", allowTail)
            }
        } finally {
            allowTail.complete(Unit)
            server.stop(0, SHUTDOWN_TIMEOUT_MS)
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

private const val FIRST_CHUNK_BYTES = 48 * 1024
private val FIRST_CHUNK = "A".repeat(FIRST_CHUNK_BYTES)
private const val LAST_CHUNK = "last"
private const val CANCEL_TIMEOUT_MS = 5_000L
private const val SHUTDOWN_TIMEOUT_MS = 1_000L
private const val FIXTURE_TIMEOUT_MS = 20_000L
private const val SLOW_CONNECT_TIMEOUT_MS = 10_000L
private const val SLOW_SOCKET_TIMEOUT_MS = 1_000L
private const val SLOW_HEADER_DELAY_MS = 2_500L
