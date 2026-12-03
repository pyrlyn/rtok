package rtok.cli

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import rtok.calibrateOrSkip
import rtok.config.Config
import rtok.http.HttpClient
import rtok.http.HttpClientFactory
import rtok.http.HttpRequest
import rtok.http.HttpResponse
import rtok.store.SerdeJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalibrateClientTest {
    /** Counted tokens are the probe length divided by this. */
    private const val CHARS_PER_TOKEN = 2

    @Test fun inputTokensReadsTheProviderField() {
        assertEquals(12, CalibrateClient.inputTokens("""{"input_tokens":12}"""))
        assertNull(CalibrateClient.inputTokens("""{"error":"no"}"""))
    }

    @Test fun aCountingClientFitsArchiveMinTokens() {
        val http =
            HttpClientFactory {
                object : HttpClient {
                    override suspend fun post(req: HttpRequest): HttpResponse {
                        val message = ((SerdeJson.parse(req.body.decodeToString()) as JsonObject)["messages"] as JsonArray)[0] as JsonObject
                        val content = (message["content"] as JsonPrimitive).content
                        val tokens = (content.length / CHARS_PER_TOKEN).coerceAtLeast(1)
                        return HttpResponse(200, """{"input_tokens":$tokens}""".encodeToByteArray())
                    }

                    override fun close() = Unit
                }
            }
        val cfg = Config()
        val samples = assertNotNullSamples(CalibrateClient.samples("test-key", cfg.stats.calibrateSamples.toInt(), http))
        val text = calibrateOrSkip(cfg.estimator, cfg.plugins.archive.minTokens, samples)
        assertTrue(text.contains("[estimator]"), text)
        assertTrue(text.contains("min_tokens = "), text)
        assertTrue("skipped" != text)
    }

    private fun assertNotNullSamples(samples: List<rtok.CalSample>?) = samples ?: error("samples")
}
