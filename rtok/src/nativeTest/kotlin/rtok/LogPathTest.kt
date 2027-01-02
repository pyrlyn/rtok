package rtok

import rtok.config.Config
import rtok.sys.env
import rtok.sys.exists
import rtok.sys.pid
import rtok.sys.setEnv
import rtok.sys.tempDir
import rtok.sys.unsetEnv
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Regression: an unfinished `Config()` used to write `./~/.rtok/logs/rtok.log` relative to the working directory. */
class LogPathTest {
    @Test fun unfinishedConfigLogsUnderRtokHomeNeverALiteralTilde() {
        val home = "${tempDir()}/rtok-logpath-${pid()}"
        val saved = env("RTOK_HOME")
        setEnv("RTOK_HOME", home)
        try {
            val log = Config().fileLog()
            assertEquals("$home/logs/rtok.log", log.path)
            appendLog(Config(), "error", "test", "logpath", "probe")
            assertTrue(exists(log.path), "log written under RTOK_HOME")
            assertFalse(exists("~"), "no literal ./~ directory in the working directory")
        } finally {
            if (saved == null) unsetEnv("RTOK_HOME") else setEnv("RTOK_HOME", saved)
        }
    }
}
