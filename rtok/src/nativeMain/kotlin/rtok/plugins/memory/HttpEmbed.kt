// OpenAI-compatible embeddings for `[plugins.memory.embed] provider = "http"`.
package rtok.plugins.memory

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import rtok.codePointCountCompat
import rtok.config.MemoryEmbed
import rtok.config.envVar
import rtok.http.HttpClientFactory
import rtok.http.HttpRequest
import rtok.http.HttpSettings
import rtok.store.SerdeJson
import rtok.store.TextEmbedder

/** `provider` value that posts note text to an embeddings endpoint. */
const val EMBED_PROVIDER_HTTP = "http"

/** `provider` value that stays on the offline hash vectors. */
const val EMBED_PROVIDER_LOCAL = "local"

private const val EMBEDDINGS_PATH = "/embeddings"
private const val CONNECT_TIMEOUT_MS = 10_000L
private const val REQUEST_TIMEOUT_MS = 30_000L

/** POST `{base}/embeddings` unless [base] already ends with that path. */
internal fun embeddingsUrl(base: String): String {
    val trimmed = base.trimEnd('/')
    return if (trimmed.endsWith(EMBEDDINGS_PATH)) trimmed else trimmed + EMBEDDINGS_PATH
}

/**
 * One note or query. A text over `max_chars`, a non-2xx response, or a vector whose length is not
 * `dimensions` returns null so the store serves plain note search.
 */
class HttpEmbedder(
    private val cfg: MemoryEmbed,
    private val http: HttpClientFactory,
) : TextEmbedder {
    override fun embed(text: String): FloatArray? = text.takeIf { it.isNotEmpty() && it.codePointCountCompat().toUInt() <= cfg.maxChars }?.let(::post)

    private fun post(text: String): FloatArray? {
        val key =
            cfg.apiKeyEnv
                .trim()
                .ifEmpty { null }
                ?.let { envVar(it) }
                ?.trim()
                ?.ifEmpty { null }
        val headers = mutableListOf("content-type" to "application/json")
        if (key != null) headers += "authorization" to "Bearer $key"
        val body =
            buildJsonObject {
                put("model", cfg.model)
                put("input", text)
            }.toString()
        val response =
            runCatching {
                http.create(HttpSettings(CONNECT_TIMEOUT_MS, REQUEST_TIMEOUT_MS, REQUEST_TIMEOUT_MS)).use { client ->
                    runBlocking { client.post(HttpRequest(embeddingsUrl(cfg.url), headers, body.encodeToByteArray())) }
                }
            }.getOrNull()
        return response?.takeIf { it.isSuccess }?.let { parseEmbedding(it.text(), cfg.dimensions) }
    }
}

/** `data[0].embedding` as floats when it has exactly [dimensions] numbers; null for any other shape. */
internal fun parseEmbedding(
    body: String,
    dimensions: UInt,
): FloatArray? {
    val first = ((SerdeJson.parse(body) as? JsonObject)?.get("data") as? JsonArray)?.firstOrNull() as? JsonObject
    val values =
        (first?.get("embedding") as? JsonArray)
            ?.takeIf { it.size.toUInt() == dimensions }
            ?.map(::finiteFloat)
    return values?.takeIf { v -> v.all { it != null } }?.map { it!! }?.toFloatArray()
}

private fun finiteFloat(e: kotlinx.serialization.json.JsonElement): Float? {
    val p = (e as? JsonPrimitive)?.takeIf { !it.isString } ?: return null
    return p.content.toFloatOrNull()?.takeIf(Float::isFinite)
}
