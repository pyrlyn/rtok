@file:Suppress("MagicNumber")

package rtok.proxy

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import rtok.plugin.sdk.WireRequest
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
        val expected =
            Json.parseToJsonElement(
                """{"stream":true,"extension":{"keep":["x",1]},"stream_options":{"include_latency":true,"include_usage":true}}""",
            )
        assertEquals(expected, OpenAiChatWire.prepareRequest(body, true))
        assertNull(OpenAiChatWire.prepareRequest(expected, true))
        assertNull(OpenAiChatWire.prepareRequest(body, false))
    }

    @Test fun anthropicSkipsOtherRolesAndMalformedBlocksWithoutLosingFollowingResults() {
        val req =
            WireRequest(
                AnthropicWire,
                Json.parseToJsonElement(
                    """{"messages":[
                        {"role":"assistant","content":[{"type":"tool_result","tool_use_id":"ignored","content":"assistant"}]},
                        {"role":"user","content":"not blocks"},
                        {"role":"user","content":[false,{"type":"tool_result"},{"type":"tool_result","tool_use_id":"good","content":"kept"}]}
                    ]}""",
                ),
            )
        val result = req.toolResults().single()
        assertEquals("good", result.id)
        assertEquals(listOf("messages", 2, "content", 2, "content"), result.path)
        assertEquals(JsonPrimitive("kept"), result.content)
    }

    @Test fun anthropicKeepsPendingSkillAcrossSkippedBlocksAndUnrelatedRoles() {
        val req =
            WireRequest(
                AnthropicWire,
                Json.parseToJsonElement(
                    """{"messages":[
                        {"role":"assistant","content":[{"type":"tool_use","name":"Skill","id":"call"}]},
                        {"role":"system","content":[{"type":"text","text":"Base directory for this skill: /ignored"}]},
                        {"role":"user","content":[null,{"type":"text","text":"not a skill"},{"type":"text","text":"Base directory for this skill: /kept"}]}
                    ]}""",
                ),
            )
        val skill = req.skills().single()
        assertEquals("call", skill.id)
        assertEquals("kept", skill.name)
        assertEquals(listOf("messages", 2, "content", 2, "text"), skill.path)
    }
}
