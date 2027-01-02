@file:Suppress("MagicNumber")

package rtok.proxy

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MESSAGES = "/v1/messages"

class ProxyPlainPosixTest {
    /** T323: a body cut off mid-stream is not a response; the next identical request reaches upstream again. */
    @Test fun proxyCacheNeverStoresATruncatedBody() {
        TruncatingUpstream(proxyFixture("anthropic_messages_body.json"), 40).use { up ->
            cacheServer("trunc", up.url).use { p ->
                val first = runCatching { postJson("${p.url}$MESSAGES", t51Request()) }.getOrNull()
                // Darwin may drop the connection before the status line is read; the proxy then answers a 502 whose
                // error body can outgrow the fixture, so a size check alone is not the cut.
                assertTrue(first == null || first.status != 200 || first.body.size < proxyFixture("anthropic_messages_body.json").size, "the client sees the cut")
                // The cache is filled before the usage row lands, so the row is the point past which a hit would show.
                p.usage(T51_SESSION)
                runCatching { postJson("${p.url}$MESSAGES", t51Request()) }
                assertEquals(2, up.hits.value, "the second request must reach upstream, not the cache")
            }
        }
    }
}
