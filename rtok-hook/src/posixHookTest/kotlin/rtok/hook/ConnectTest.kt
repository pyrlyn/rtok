@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package rtok.hook

import kotlinx.cinterop.IntVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import platform.posix.AF_UNIX
import platform.posix.SOCK_STREAM
import platform.posix.close
import platform.posix.socketpair
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConnectTest {
    @Test fun writeAllAndReadExactRoundTripOverSocketPair() {
        memScoped {
            val fds = allocArray<IntVar>(2)
            assertEquals(0, socketpair(AF_UNIX, SOCK_STREAM, 0, fds))
            try {
                val payload = ByteArray(1024) { (it % 251).toByte() }
                assertTrue(writeAll(fds[0], payload))
                assertContentEquals(payload, readExact(fds[1], payload.size))
            } finally {
                close(fds[0])
                close(fds[1])
            }
        }
    }
}
