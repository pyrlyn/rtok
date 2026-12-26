@file:Suppress("MagicNumber")

package rtok.plugins.memory

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rtok.config.Config
import rtok.config.MemoryEmbed
import rtok.http.HttpClient
import rtok.http.HttpClientFactory
import rtok.http.HttpRequest
import rtok.http.HttpResponse
import rtok.plugin.embedSettings
import rtok.store.SerdeJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val DIMS = 3u
private const val MAX_CHARS = 4u

class HttpEmbedTest {
    @Test fun embeddingsUrlAppendsThePathOnce() {
        assertEquals("http://embed.test/v1/embeddings", embeddingsUrl("http://embed.test/v1"))
        assertEquals("http://embed.test/v1/embeddings", embeddingsUrl("http://embed.test/v1/"))
        assertEquals("http://embed.test/v1/embeddings", embeddingsUrl("http://embed.test/v1/embeddings"))
    }

    @Test fun localProviderStaysOnHashVectors() {
        val settings = embedSettings(Config().plugins.memory.embed)
        assertEquals(EMBED_PROVIDER_LOCAL, settings.provider)
        assertTrue(settings.hybrid)
        assertNull(settings.remote)
        assertFalse(
            Config()
                .plugins.memory.embed.enabled,
        )
    }

    @Test fun httpProviderParsesAMatchingVectorAndSkipsALongNote() {
        val factory =
            HttpClientFactory {
                object : HttpClient {
                    override suspend fun post(req: HttpRequest): HttpResponse {
                        val doc = SerdeJson.parse(req.body.decodeToString()) as JsonObject
                        assertEquals("m", (doc["model"] as JsonPrimitive).content)
                        assertTrue(req.url.endsWith("/embeddings"))
                        return HttpResponse(200, """{"data":[{"embedding":[1.0,0.0,0.0]}]}""".encodeToByteArray())
                    }

                    override fun close() = Unit
                }
            }
        val cfg = MemoryEmbed(provider = EMBED_PROVIDER_HTTP, url = "http://embed.test/v1", model = "m", dimensions = DIMS, maxChars = MAX_CHARS)
        val remote = embedSettings(cfg, factory).remote!!
        val got = remote.embed("hi")!!
        assertEquals(DIMS.toInt(), got.size)
        assertEquals(1f, got[0])
        assertNull(remote.embed("hello"))
    }

    @Test fun aWrongLengthVectorIsRejected() {
        assertNull(parseEmbedding("""{"data":[{"embedding":[1.0]}]}""", DIMS))
        val ok = parseEmbedding("""{"data":[{"embedding":[1.0,2.0,3.0]}]}""", DIMS)!!
        assertEquals(listOf(1f, 2f, 3f), ok.toList())
        assertNull(parseEmbedding("""{"data":[{"embedding":[1.0,"x",3.0]}]}""", DIMS))
        assertNull(parseEmbedding("""{"data":[{"embedding":["1.0",2.0,3.0]}]}""", DIMS))
        assertNull(parseEmbedding("""{"data":[{"embedding":["NaN",2.0,3.0]}]}""", DIMS))
        assertNull(parseEmbedding("""{"data":[{"embedding":[1e40,2.0,3.0]}]}""", DIMS))
    }
}
