package rtok.http.ktor

import io.ktor.client.engine.winhttp.WinHttpClientEngineConfig
import io.ktor.client.plugins.HttpTimeoutCapability
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class WinHttpEngineTest {
    @Test
    fun selectsWinHttpWithNativeTimeoutSupport() {
        val engine = platformEngine()
        try {
            assertIs<WinHttpClientEngineConfig>(engine.config)
            assertTrue(HttpTimeoutCapability in engine.supportedCapabilities)
            assertFalse(engineEnforcesSocketTimeout)
        } finally {
            engine.close()
        }
    }
}
