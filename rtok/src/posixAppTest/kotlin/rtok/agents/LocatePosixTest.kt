@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.agents

import kotlinx.cinterop.convert
import platform.posix.chmod
import rtok.config.Config
import rtok.sys.createDirAll
import rtok.sys.tempDir
import rtok.sys.writeString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource

private val EXEC_MODE: UShort = "755".toUShort(radix = 8)

private fun scratch(name: String): String = "${tempDir()}/rtok-locate-$name-${kotlin.random.Random.nextLong().toULong()}".also(::createDirAll)

private fun script(
    dir: String,
    name: String,
    body: String,
): String = "$dir/$name".also { writeString(it, "#!/bin/sh\n$body") }.also { chmod(it, EXEC_MODE.convert()) }

class HostBinsPosixTest {
    @Test fun findBinSkipsDirsOutsideTheLimit() {
        val root = scratch("find-bin")
        val inside = "$root/bin".also(::createDirAll)
        val outside = "$root/other".also(::createDirAll)
        writeString("$inside/claude", "")
        writeString("$outside/claude", "")
        val path = "$outside:$inside"
        assertEquals("$inside/claude", HostBins.findBin("claude", path, inside))
        assertEquals("$outside/claude", HostBins.findBin("claude", path))
        assertNull(HostBins.findBin("claude", path, "$inside/missing"))
        assertNull(HostBins.findBin("claude", null))
    }
}

class AppVersionPosixTest {
    /** T168: npm wrappers print noise ahead of the real version line. */
    @Test fun appVersionSkipsWrapperNoiseAheadOfTheRealVersion() {
        val bin = script(scratch("noise"), "rtok-test-noisy", "echo 'Package extraction took 1234ms'\necho '0.1.0 (fake copilot)'\n")
        assertEquals("0.1.0 (fake copilot)", AppVersion.of(Config(), "copilot", Variant(Kind.Cli, "noisy", listOf(bin), emptyList())))
    }

    /** T280: a `--version` that never answers, with a helper holding its stdout, costs one probe limit. */
    @Test fun appVersionGivesUpOnACliThatNeverAnswers() {
        val bin = script(scratch("hang"), "rtok-test-hang", "sleep 60 &\nsleep 60\n")
        val start = TimeSource.Monotonic.markNow()
        assertEquals("-", AppVersion.of(Config(), "cursor", Variant(Kind.Cli, "hang", listOf(bin), emptyList())))
        val ms = start.elapsedNow().inWholeMilliseconds
        assertTrue(ms < AppVersion.PROBE_LIMIT_MS + SLACK_MS, "$ms ms")
    }

    private companion object {
        const val SLACK_MS = 2_000L
    }
}
