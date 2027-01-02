@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.agents

import kotlinx.cinterop.convert
import platform.posix.chmod
import rtok.config.Config
import rtok.support.diskConfig
import rtok.sys.createDirAll
import rtok.sys.listDir
import rtok.sys.symlink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val CLOSED = 0
private const val OPEN = 493
private const val MINUTE = 60

private fun put(
    path: String,
    n: Int,
) = putFile(path, ByteArray(n) { 'x'.code.toByte() })

class JunkClearPosixTest {
    private fun config(name: String): Pair<Config, String> = diskConfig(name)

    @Test
    fun theLockfileWalkIgnoresLinksAndRefusesWhatItCannotRead() {
        val (_, dir) = config("junk-clear-lock-walk")
        put("$dir/outside/Cargo.lock", 1)
        put("$dir/cache/blob", 1)
        symlink("$dir/outside", "$dir/cache/link")
        val far = TimeSource.Monotonic.markNow() + MINUTE.seconds
        assertEquals(null, JunkClearCheck.lockfileUnder("$dir/cache", far).getOrThrow())
        val closed = "$dir/cache/closed"
        createDirAll(closed)
        chmod(closed, CLOSED.toUShort().convert())
        val readable = runCatching { listDir(closed) }.isSuccess
        val res = JunkClearCheck.lockfileUnder("$dir/cache", far)
        chmod(closed, OPEN.toUShort().convert())
        // Running as root reads everything; the refusal is only observable otherwise.
        assertTrue(readable || res.isFailure, "$res")
        assertTrue(JunkClearCheck.lockfileUnder("$dir/cache", TimeSource.Monotonic.markNow()).isFailure)
    }
}
