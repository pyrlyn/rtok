@file:Suppress("MagicNumber")

package rtok.proxy

import kotlinx.serialization.json.Json
import kotlin.test.*

class ProviderWireTest {
    @Test fun intFieldAcceptsWholeNumberFloats() {
        val usage = Json.parseToJsonElement("""{"input_tokens":10.0,"output_tokens":2}""")
        assertEquals(10, intField(usage, "input_tokens"))
        assertEquals(2, intField(usage, "output_tokens"))
        assertEquals(0, intField(usage, "missing"))
    }

    @Test fun wireReportsOwnProviderAndApi() {
        val cases =
            listOf(
                Triple("/v1/messages", Wires.ANTHROPIC_PROVIDER, Wires.API_ANTHROPIC),
                Triple("/v1/chat/completions", Wires.OPENAI_PROVIDER, Wires.API_OPENAI_CHAT),
                Triple("/v1/responses", Wires.OPENAI_PROVIDER, Wires.API_OPENAI_RESPONSES),
                Triple("/v1beta/models/gemini-2.0-flash:generateContent", Wires.GEMINI_PROVIDER, Wires.API_GEMINI),
                Triple("/v1beta/models/gemini-2.0-flash:streamGenerateContent", Wires.GEMINI_PROVIDER, Wires.API_GEMINI),
            )
        for ((path, provider, api) in cases) {
            val w = Wires.forPath(path)!!
            assertEquals(provider, w.provider, path)
            assertEquals(api, w.api, path)
        }
    }
    @Test fun openAiStreamingChangePreservesUnknownFieldsAndCallerOptions() {
        val body = Json.parseToJsonElement("""{"stream":true,"extension":{"keep":["x",1]},"stream_options":{"include_latency":true}}""")
        val expected = Json.parseToJsonElement(
            """{"stream":true,"extension":{"keep":["x",1]},"stream_options":{"include_latency":true,"include_usage":true}}""",
        )
        assertEquals(expected, OpenAiChatWire.prepareRequest(body, true))
        assertNull(OpenAiChatWire.prepareRequest(expected, true))
        assertNull(OpenAiChatWire.prepareRequest(body, false))
    }

}
