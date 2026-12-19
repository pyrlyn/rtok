package rtok.proxy

import kotlinx.serialization.json.*
import rtok.store.SerdeJson

object Responses {
    private fun isSse(contentType: String?) = contentType?.contains("text/event-stream") == true

    /**
     * The JSON payloads of an SSE body's `data:` lines, skipping `[DONE]` and unparseable lines. The capture
     * is a byte prefix, so it is decoded lossily (T584): a damaged tail is one unparseable event.
     */
    private fun sseEvents(body: ByteArray): Sequence<JsonElement> =
        body.decodeToString().lineSequence().mapNotNull { line ->
            val data =
                line
                    .removeSuffix("\r")
                    .takeIf { it.startsWith("data:") }
                    ?.removePrefix("data:")
                    ?.trim()
            data?.takeIf { it.isNotEmpty() && it != "[DONE]" }?.let(SerdeJson::parse)
        }

    private fun json(body: ByteArray): JsonElement? = runCatching { body.decodeToString(throwOnInvalidSequence = true) }.getOrNull()?.let(SerdeJson::parse)

    /** Decode JSON or SSE response usage through [wire]. */
    fun usage(
        wire: Wire,
        contentType: String?,
        body: ByteArray,
    ): Usage? =
        if (isSse(contentType)) {
            sseEvents(body).mapNotNull(wire::usageFromSse).fold(null as Usage?) { acc, u -> (acc ?: Usage()).merge(u) }
        } else {
            json(body)?.let(wire::usageFromBody)
        }

    /** The tier the provider says it served the request on (T385.12.2); the last stream mention wins. */
    fun serviceTier(
        contentType: String?,
        body: ByteArray,
    ): String? = if (isSse(contentType)) sseEvents(body).mapNotNull(::tier).lastOrNull() else json(body)?.let(::tier)

    private fun tier(v: JsonElement): String? {
        val o = v as? JsonObject
        return o.str("service_tier")
            ?: o?.get("usage").str("service_tier")
            ?: o?.get("response").str("service_tier")
            ?: (o?.get("message") as? JsonObject)?.get("usage").str("service_tier")
    }
}
