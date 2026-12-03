// `rtok stats --calibrate`: ask Anthropic `count_tokens` for one probe per class slot.
package rtok.cli

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import rtok.CALIBRATE_CLASSES
import rtok.CalSample
import rtok.calibrateProbe
import rtok.http.HttpClient
import rtok.http.HttpClientFactory
import rtok.http.HttpRequest
import rtok.http.HttpSettings
import rtok.http.ktor.KtorHttp
import rtok.store.SerdeJson

object CalibrateClient {
    /** Env var whose value is sent as `x-api-key`. Empty or unset skips calibration. */
    const val KEY_ENV = "ANTHROPIC_API_KEY"

    const val URL = "https://api.anthropic.com/v1/messages/count_tokens"

    /** Same model as `[plugins.compress.llm]`, so one current model id is maintained, not two. */
    val MODEL = rtok.config.CompressLlm().model
    const val ANTHROPIC_VERSION = "2023-06-01"
    const val CONNECT_TIMEOUT_MS = 10_000L
    const val REQUEST_TIMEOUT_MS = 30_000L

    /**
     * [count] is `[stats] calibrate_samples`, split across [CALIBRATE_CLASSES]. Null when any call fails,
     * so the command prints `skipped` instead of a partial fit.
     */
    fun samples(
        key: String,
        count: Int,
        http: HttpClientFactory = KtorHttp.FACTORY,
    ): List<CalSample>? =
        runCatching {
            http.create(HttpSettings(CONNECT_TIMEOUT_MS, REQUEST_TIMEOUT_MS, REQUEST_TIMEOUT_MS)).use { client ->
                val perClass = (count / CALIBRATE_CLASSES.size).coerceAtLeast(1)
                val out = mutableListOf<CalSample>()
                for (cls in CALIBRATE_CLASSES) {
                    for (index in 1..perClass) {
                        val text = calibrateProbe(cls, index)
                        val tokens = countTokens(client, key, text) ?: return null
                        out += CalSample(cls, text, tokens)
                    }
                }
                out
            }
        }.getOrNull()

    internal fun countBody(text: String): String =
        buildJsonObject {
            put("model", MODEL)
            put(
                "messages",
                JsonArray(
                    listOf(
                        buildJsonObject {
                            put("role", "user")
                            put("content", text)
                        },
                    ),
                ),
            )
        }.toString()

    internal fun inputTokens(body: String): Int? {
        val doc = SerdeJson.parse(body) as? JsonObject ?: return null
        return (doc["input_tokens"] as? JsonPrimitive)?.content?.toIntOrNull()
    }

    private fun countTokens(
        client: HttpClient,
        key: String,
        text: String,
    ): Int? {
        val response =
            runBlocking {
                client.post(
                    HttpRequest(
                        URL,
                        listOf(
                            "x-api-key" to key,
                            "anthropic-version" to ANTHROPIC_VERSION,
                            "content-type" to "application/json",
                        ),
                        countBody(text).encodeToByteArray(),
                    ),
                )
            }
        return if (response.isSuccess) inputTokens(response.text()) else null
    }
}
