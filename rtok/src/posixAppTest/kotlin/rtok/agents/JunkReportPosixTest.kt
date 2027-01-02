@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.agents

import kotlinx.cinterop.convert
import platform.posix.chmod
import rtok.support.diskConfig
import rtok.sys.diskUsageUntil
import kotlin.test.Test
import kotlin.test.assertTrue

private const val SMALL = 10
private const val BLOCK = 4096L
private const val CLOSED = 0
private const val OPEN = 493

class JunkReportPosixTest {
    @Test
    fun anUnreadableFolderIsReportedNotFatal() {
        val (_, dir) = diskConfig("junk-denied")
        val locked = "$dir/locked"
        write("$locked/f", SMALL)
        chmod(locked, CLOSED.toUShort().convert())
        val usage = diskUsageUntil(locked, null)
        chmod(locked, OPEN.toUShort().convert())
        // A superuser reads it anyway, which is not the case under test.
        if (!usage.denied) assertTrue(usage.bytes > 0)
        assertTrue(usage.denied || usage.bytes > BLOCK)
    }
}
