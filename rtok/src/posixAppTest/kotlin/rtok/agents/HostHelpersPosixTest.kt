package rtok.agents

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HostHelpersPosixTest {
    @Test fun progressRunnerEnvReachesTheChild() {
        val out =
            rtok.sys
                .ProgressRunner("", "/bin/sh", listOf("-c", "printf %s \"\$RTOK_T_ENV\""))
                .quiet()
                .env("RTOK_T_ENV", "v1")
                .runCapped(1024)
                .first
        assertEquals("v1", out.stdout.decodeToString())
        assertNull(out.exitCode.takeIf { it != 0 })
    }
}
