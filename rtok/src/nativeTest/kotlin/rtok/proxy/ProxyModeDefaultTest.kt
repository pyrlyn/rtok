package rtok.proxy

import rtok.config.Config
import rtok.config.PROXY_MODE_COMPRESS
import rtok.config.PROXY_MODE_PASSTHROUGH
import rtok.config.envVar
import rtok.estimate
import rtok.plugin.sdk.Class
import rtok.plugin.sdk.Ctx
import rtok.plugin.sdk.WireRequest
import rtok.plugins.Registry
import rtok.store.SerdeJson
import rtok.support.withRuntime
import rtok.sys.readToString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Floor for `proxy/anthropic_messages_6turns.json`: two of six 400-line tool results leave
 * the live zone. Head (8) and tail (4) stay. About 32,000 characters leave the body.
 */
private const val FIXTURE_SIX_TURN_SAVED_TOKENS_FLOOR = 8000

class ProxyModeDefaultTest {
    @Test fun compressIsTheDefaultAndPassthroughStaysAvailable() {
        assertEquals(PROXY_MODE_COMPRESS, Config().proxy.mode)
        val pinned = Config().proxy { copy(mode = PROXY_MODE_PASSTHROUGH) }
        assertEquals(PROXY_MODE_PASSTHROUGH, pinned.proxy.mode)
    }

    @Test fun sixTurnFixtureSavesTokensWhenTheAgentLaneCompresses() {
        val raw = readToString("${envVar("RTOK_FIXTURES")}/proxy/anthropic_messages_6turns.json")
        val wire = Wires.forPath("/v1/messages")!!
        val before = SerdeJson.encode(SerdeJson.parse(raw)!!)
        withRuntime("proxy-mode-fixture") { rt ->
            assertEquals(PROXY_MODE_COMPRESS, rt.config.proxy.mode)
            assertTrue(Lane.Agent.policy(rt.config.proxy.lanes).compress)
            val req = WireRequest(wire, SerdeJson.parse(before)!!)
            val cx = Ctx(rt)
            var changed = false
            for (plugin in Registry.new(rt.config).enabled()) {
                if (plugin.proxyFilter(req, cx).isNotEmpty()) changed = true
            }
            assertTrue(changed, "archive should rewrite the two oldest tool results")
            val after = Noise.strip(wire, SerdeJson.encode(req.body).encodeToByteArray()).decodeToString()
            val rates = rt.config.estimator
            val beforeTokens = estimate(before, Class.Json, rates)
            val afterTokens = estimate(after, Class.Json, rates)
            val saved = beforeTokens - afterTokens
            assertTrue(saved >= FIXTURE_SIX_TURN_SAVED_TOKENS_FLOOR, "saved $saved before $beforeTokens after $afterTokens")
        }
    }
}
